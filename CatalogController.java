package com.retailmanagement.controller;

import com.retailmanagement.dto.CatalogDto;
import com.retailmanagement.security.Roles;
import com.retailmanagement.service.CatalogService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class CatalogController {
    private final CatalogService service;

    @GetMapping("/api/categories")
    public List<CatalogDto.CategoryResponse> categories(@RequestParam(required = false) String q, @RequestParam(defaultValue = "false") boolean activeOnly) {
        return service.listCategories(q, activeOnly);
    }

    @PostMapping("/api/categories") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize(Roles.ADMINS)
    public CatalogDto.CategoryResponse create(@Valid @RequestBody CatalogDto.CategoryRequest r) { return service.createCategory(r); }

    @PutMapping("/api/categories/{id}") @PreAuthorize(Roles.ADMINS)
    public CatalogDto.CategoryResponse update(@PathVariable Long id, @Valid @RequestBody CatalogDto.CategoryRequest r) { return service.updateCategory(id, r); }

    @DeleteMapping("/api/categories/{id}") @PreAuthorize(Roles.ADMINS)
    public void delete(@PathVariable Long id, @RequestParam(required = false) Long reassignTo) { service.deleteCategory(id, reassignTo); }

    @GetMapping("/api/brands")
    public List<CatalogDto.BrandResponse> brands() { return service.listBrands(); }

    @PostMapping("/api/brands") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize(Roles.ADMINS)
    public CatalogDto.BrandResponse createBrand(@Valid @RequestBody CatalogDto.BrandRequest r) { return service.createBrand(r); }
}
