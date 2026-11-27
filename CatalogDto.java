package com.retailmanagement.dto;

import com.retailmanagement.entity.Brand;
import com.retailmanagement.entity.Category;
import jakarta.validation.constraints.*;

public final class CatalogDto {
    private CatalogDto() { }

    public record CategoryRequest(@NotBlank @Size(max = 100) String name, @Size(max = 300) String description, Boolean active) { }
    public record CategoryResponse(Long id, String name, String description, boolean active, long productCount) {
        public static CategoryResponse of(Category c, long count) { return new CategoryResponse(c.getId(), c.getName(), c.getDescription(), c.isActive(), count); }
    }
    public record BrandRequest(@NotBlank @Size(max = 100) String name) { }
    public record BrandResponse(Long id, String name) {
        public static BrandResponse from(Brand b) { return new BrandResponse(b.getId(), b.getName()); }
    }
}
