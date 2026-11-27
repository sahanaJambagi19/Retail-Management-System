package com.retailmanagement.service;

import com.retailmanagement.dto.CatalogDto;
import com.retailmanagement.entity.Brand;
import com.retailmanagement.entity.Category;
import com.retailmanagement.exception.ApiException;
import com.retailmanagement.repository.BrandRepository;
import com.retailmanagement.repository.CategoryRepository;
import com.retailmanagement.repository.ProductRepository;
import com.retailmanagement.util.PageUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CatalogService {
    private final CategoryRepository categories;
    private final BrandRepository brands;
    private final ProductRepository products;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public List<CatalogDto.CategoryResponse> listCategories(String q, boolean activeOnly) {
        return categories.search(PageUtil.like(q)).stream().filter(c -> !activeOnly || c.isActive())
                .map(c -> CatalogDto.CategoryResponse.of(c, products.countByCategoryId(c.getId()))).toList();
    }

    @Transactional
    public CatalogDto.CategoryResponse createCategory(CatalogDto.CategoryRequest r) {
        if (categories.existsByNameIgnoreCase(r.name().trim())) throw ApiException.conflict("DUPLICATE_CATEGORY", "A category with this name already exists");
        Category c = new Category();
        c.setName(r.name().trim()); c.setDescription(r.description()); c.setActive(r.active() == null || r.active());
        categories.save(c);
        audit.log("CATEGORY_CREATED", "Category", c.getId(), c.getName());
        return CatalogDto.CategoryResponse.of(c, 0);
    }

    @Transactional
    public CatalogDto.CategoryResponse updateCategory(Long id, CatalogDto.CategoryRequest r) {
        Category c = categories.findById(id).orElseThrow(() -> ApiException.notFound("Category"));
        if (categories.existsByNameIgnoreCaseAndIdNot(r.name().trim(), id)) throw ApiException.conflict("DUPLICATE_CATEGORY", "A category with this name already exists");
        c.setName(r.name().trim()); c.setDescription(r.description());
        if (r.active() != null) c.setActive(r.active());
        audit.log("CATEGORY_UPDATED", "Category", id, c.getName());
        return CatalogDto.CategoryResponse.of(c, products.countByCategoryId(id));
    }

    /** A category that still has products can only be deleted if those products are reassigned to another category. */
    @Transactional
    public void deleteCategory(Long id, Long reassignTo) {
        Category c = categories.findById(id).orElseThrow(() -> ApiException.notFound("Category"));
        long count = products.countByCategoryId(id);
        if (count > 0) {
            if (reassignTo == null)
                throw ApiException.conflict("CATEGORY_NOT_EMPTY", "Category has " + count + " product(s). Choose another category to move them to before deleting.");
            if (reassignTo.equals(id)) throw ApiException.badRequest("INVALID_REASSIGN", "Choose a different category");
            categories.findById(reassignTo).orElseThrow(() -> ApiException.notFound("Target category"));
            products.reassignCategory(id, reassignTo);
        }
        categories.delete(c);
        audit.log("CATEGORY_DELETED", "Category", id, c.getName() + (count > 0 ? " (moved " + count + " products)" : ""));
    }

    @Transactional(readOnly = true)
    public List<CatalogDto.BrandResponse> listBrands() { return brands.findByActiveTrueOrderByName().stream().map(CatalogDto.BrandResponse::from).toList(); }

    @Transactional
    public CatalogDto.BrandResponse createBrand(CatalogDto.BrandRequest r) {
        if (brands.existsByNameIgnoreCase(r.name().trim())) throw ApiException.conflict("DUPLICATE_BRAND", "Brand already exists");
        Brand b = new Brand(); b.setName(r.name().trim()); brands.save(b);
        audit.log("BRAND_CREATED", "Brand", b.getId(), b.getName());
        return CatalogDto.BrandResponse.from(b);
    }
}
