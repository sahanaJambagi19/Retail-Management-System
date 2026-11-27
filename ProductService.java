package com.retailmanagement.service;

import com.retailmanagement.dto.PageResponse;
import com.retailmanagement.dto.ProductDto;
import com.retailmanagement.entity.*;
import com.retailmanagement.enums.EntityStatus;
import com.retailmanagement.enums.MovementType;
import com.retailmanagement.exception.ApiException;
import com.retailmanagement.repository.*;
import com.retailmanagement.security.AuthUser;
import com.retailmanagement.security.SecurityUtil;
import com.retailmanagement.util.PageUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ProductService {
    private static final Set<String> SORTS = Set.of("name", "sku", "sellingPrice", "purchasePrice", "createdAt", "id");
    private final ProductRepository products;
    private final CategoryRepository categories;
    private final BrandRepository brands;
    private final InventoryRepository inventory;
    private final StockService stock;
    private final BranchResolver branchResolver;
    private final AuditService audit;
    @Value("${app.upload.dir}") private String uploadDir;
    @Value("${app.upload.max-image-bytes}") private long maxImageBytes;

    /** Maps products to DTOs with ONE inventory query for the whole page (no N+1). branchId==null => total across branches. */
    @Transactional(readOnly = true)
    public List<ProductDto.Response> toResponses(List<Product> list, Long branchId) {
        if (list.isEmpty()) return List.of();
        List<Long> ids = list.stream().map(Product::getId).toList();
        Map<Long, Integer> qty = new HashMap<>();
        List<Object[]> rows = branchId == null ? inventory.totalsByProduct(ids) : inventory.branchQuantities(branchId, ids);
        for (Object[] r : rows) qty.put((Long) r[0], ((Number) r[1]).intValue());
        return list.stream().map(p -> ProductDto.Response.from(p, qty.getOrDefault(p.getId(), 0))).toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductDto.Response> search(String q, Long categoryId, EntityStatus status, int page, int size, String sort) {
        Page<Product> p = products.search(PageUtil.like(q), categoryId, status, PageUtil.of(page, size, sort, SORTS, "id,desc"));
        List<ProductDto.Response> content = toResponses(p.getContent(), null);
        return new PageResponse<>(content, p.getNumber(), p.getSize(), p.getTotalElements(), p.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ProductDto.Response get(Long id) {
        Product p = products.findById(id).orElseThrow(() -> ApiException.notFound("Product"));
        return toResponses(List.of(p), null).get(0);
    }

    private static String blankToNull(String s) { return s == null || s.isBlank() ? null : s.trim(); }

    private void apply(Product p, ProductDto.Request r) {
        p.setName(r.name().trim()); p.setSku(r.sku().trim()); p.setBarcode(blankToNull(r.barcode()));
        p.setDescription(blankToNull(r.description()));
        p.setCategory(categories.findById(r.categoryId()).orElseThrow(() -> ApiException.badRequest("INVALID_CATEGORY", "Category not found")));
        p.setBrand(r.brandId() == null ? null : brands.findById(r.brandId()).orElseThrow(() -> ApiException.badRequest("INVALID_BRAND", "Brand not found")));
        p.setPurchasePrice(r.purchasePrice()); p.setSellingPrice(r.sellingPrice());
        p.setTaxPercent(r.taxPercent() == null ? java.math.BigDecimal.ZERO : r.taxPercent());
        p.setMinStock(r.minStock() == null ? 0 : r.minStock());
        p.setUnit(blankToNull(r.unit()) == null ? "PCS" : r.unit().trim().toUpperCase());
        p.setPerishable(r.perishable()); p.setExpiryDate(r.perishable() ? r.expiryDate() : null);
        if (r.status() != null) p.setStatus(r.status());
    }

    @Transactional
    public ProductDto.Response create(ProductDto.Request r) {
        if (products.existsBySkuIgnoreCase(r.sku().trim())) throw ApiException.conflict("DUPLICATE_SKU", "SKU '" + r.sku() + "' already exists");
        if (blankToNull(r.barcode()) != null && products.existsByBarcode(r.barcode().trim())) throw ApiException.conflict("DUPLICATE_BARCODE", "Barcode already exists");
        Product p = new Product();
        apply(p, r);
        products.save(p);
        AuthUser u = SecurityUtil.current();
        Branch b = branchResolver.resolve(u);
        Inventory inv = stock.lock(p.getId(), b.getId());
        if (r.openingStock() != null && r.openingStock() > 0)
            stock.apply(inv, r.openingStock(), MovementType.OPENING, "PRODUCT", p.getId(), u.id(), "Opening stock");
        audit.log("PRODUCT_CREATED", "Product", p.getId(), p.getSku() + " - " + p.getName() + " @ " + p.getSellingPrice());
        return get(p.getId());
    }

    @Transactional
    public ProductDto.Response update(Long id, ProductDto.Request r) {
        Product p = products.findById(id).orElseThrow(() -> ApiException.notFound("Product"));
        if (products.existsBySkuIgnoreCaseAndIdNot(r.sku().trim(), id)) throw ApiException.conflict("DUPLICATE_SKU", "SKU '" + r.sku() + "' already exists");
        if (blankToNull(r.barcode()) != null && products.existsByBarcodeAndIdNot(r.barcode().trim(), id)) throw ApiException.conflict("DUPLICATE_BARCODE", "Barcode already exists");
        String before = p.getSellingPrice() + "/" + p.getPurchasePrice() + "/" + p.getStatus();
        apply(p, r);
        products.save(p);
        audit.log("PRODUCT_UPDATED", "Product", id, p.getSku() + " price/cost/status " + before + " -> " + p.getSellingPrice() + "/" + p.getPurchasePrice() + "/" + p.getStatus());
        return get(id);
    }

    /** Products are never hard-deleted (sales history references them); DELETE deactivates. */
    @Transactional
    public void deactivate(Long id) {
        Product p = products.findById(id).orElseThrow(() -> ApiException.notFound("Product"));
        p.setStatus(EntityStatus.INACTIVE);
        audit.log("PRODUCT_DEACTIVATED", "Product", id, p.getSku());
    }

    /** Validates type by magic bytes (not the client-supplied content type) and size, stores under a random name. */
    @Transactional
    public ProductDto.Response uploadImage(Long id, MultipartFile file) {
        Product p = products.findById(id).orElseThrow(() -> ApiException.notFound("Product"));
        p.setImagePath(storeImage(file, "p" + id + "-" + UUID.randomUUID()));
        audit.log("PRODUCT_IMAGE_UPDATED", "Product", id, p.getSku());
        return get(id);
    }

    public String storeImage(MultipartFile file, String baseName) {
        if (file == null || file.isEmpty()) throw ApiException.badRequest("NO_FILE", "No file uploaded");
        if (file.getSize() > maxImageBytes) throw ApiException.badRequest("FILE_TOO_LARGE", "Image must be 2 MB or smaller");
        try {
            byte[] b = file.getBytes();
            String ext;
            if (b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') ext = "png";
            else if (b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) ext = "jpg";
            else if (b.length > 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') ext = "webp";
            else throw ApiException.badRequest("INVALID_IMAGE", "Only PNG, JPEG or WebP images are allowed");
            Path dir = Path.of(uploadDir).toAbsolutePath();
            Files.createDirectories(dir);
            String name = baseName + "." + ext;
            Files.write(dir.resolve(name), b);
            return name;
        } catch (IOException e) {
            throw new ApiException(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR, "UPLOAD_FAILED", "Could not store the image");
        }
    }

    /** POS lookup: stock shown is for the cashier's own branch. */
    @Transactional(readOnly = true)
    public List<ProductDto.Response> posSearch(String q, Long categoryId, int size) {
        AuthUser u = SecurityUtil.current();
        Branch b = branchResolver.resolve(u);
        List<Product> list = products.search(PageUtil.like(q), categoryId, EntityStatus.ACTIVE, PageUtil.of(0, size, "name,asc", SORTS, "name,asc")).getContent();
        return toResponses(list, b.getId());
    }

    @Transactional(readOnly = true)
    public ProductDto.Response byCode(String code) {
        Product p = products.findByBarcode(code.trim()).or(() -> products.findBySkuIgnoreCase(code.trim()))
                .filter(x -> x.getStatus() == EntityStatus.ACTIVE).orElseThrow(() -> ApiException.notFound("Product with code '" + code + "'"));
        return toResponses(List.of(p), branchResolver.resolve(SecurityUtil.current()).getId()).get(0);
    }
}
