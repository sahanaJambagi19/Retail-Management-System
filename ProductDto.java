package com.retailmanagement.dto;

import com.retailmanagement.entity.Product;
import com.retailmanagement.enums.EntityStatus;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;

public final class ProductDto {
    private ProductDto() { }

    public record Request(
            @NotBlank @Size(max = 200) String name,
            @NotBlank @Size(max = 60) @Pattern(regexp = "^[A-Za-z0-9._\\-/]+$", message = "SKU may only contain letters, digits and . _ - /") String sku,
            @Size(max = 60) String barcode,
            @Size(max = 2000) String description,
            @NotNull Long categoryId,
            Long brandId,
            @NotNull @DecimalMin(value = "0.00", message = "Purchase price cannot be negative") @Digits(integer = 10, fraction = 2) BigDecimal purchasePrice,
            @NotNull @DecimalMin(value = "0.00", inclusive = false, message = "Selling price must be greater than zero") @Digits(integer = 10, fraction = 2) BigDecimal sellingPrice,
            @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal taxPercent,
            @Min(0) Integer minStock,
            @Size(max = 20) String unit,
            boolean perishable,
            LocalDate expiryDate,
            EntityStatus status,
            @Min(0) Integer openingStock) { }

    public record Response(Long id, String name, String sku, String barcode, String description, Long categoryId, String categoryName,
                           Long brandId, String brandName, BigDecimal purchasePrice, BigDecimal sellingPrice, BigDecimal taxPercent,
                           int currentStock, int minStock, String unit, String imageUrl, boolean perishable, LocalDate expiryDate,
                           EntityStatus status, BigDecimal profitMargin, LocalDateTime createdAt, LocalDateTime updatedAt) {
        public static Response from(Product p, int stock) {
            // margin % on selling price (ex-tax): (sell - cost) / sell
            BigDecimal margin = p.getSellingPrice().signum() == 0 ? BigDecimal.ZERO
                    : p.getSellingPrice().subtract(p.getPurchasePrice()).multiply(BigDecimal.valueOf(100)).divide(p.getSellingPrice(), 2, RoundingMode.HALF_UP);
            return new Response(p.getId(), p.getName(), p.getSku(), p.getBarcode(), p.getDescription(),
                    p.getCategory().getId(), p.getCategory().getName(),
                    p.getBrand() == null ? null : p.getBrand().getId(), p.getBrand() == null ? null : p.getBrand().getName(),
                    p.getPurchasePrice(), p.getSellingPrice(), p.getTaxPercent(), stock, p.getMinStock(), p.getUnit(),
                    p.getImagePath() == null ? null : (p.getImagePath().startsWith("/") ? p.getImagePath() : "/uploads/" + p.getImagePath()), p.isPerishable(), p.getExpiryDate(),
                    p.getStatus(), margin, p.getCreatedAt(), p.getUpdatedAt());
        }
    }
}
