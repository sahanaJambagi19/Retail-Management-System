package com.retailmanagement.controller;

import com.retailmanagement.dto.PageResponse;
import com.retailmanagement.dto.ProductDto;
import com.retailmanagement.enums.EntityStatus;
import com.retailmanagement.security.Roles;
import com.retailmanagement.service.ProductService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {
    private final ProductService service;

    @GetMapping
    public PageResponse<ProductDto.Response> list(@RequestParam(required = false) String q, @RequestParam(required = false) Long categoryId,
                                                  @RequestParam(required = false) EntityStatus status,
                                                  @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size,
                                                  @RequestParam(required = false) String sort) {
        return service.search(q, categoryId, status, page, size, sort);
    }

    @GetMapping("/search")
    public List<ProductDto.Response> search(@RequestParam(required = false) String q, @RequestParam(required = false) Long categoryId,
                                            @RequestParam(defaultValue = "30") int size) {
        return service.posSearch(q, categoryId, size);
    }

    @GetMapping("/code/{code}")
    public ProductDto.Response byCode(@PathVariable String code) { return service.byCode(code); }

    @GetMapping("/{id}")
    public ProductDto.Response get(@PathVariable Long id) { return service.get(id); }

    @PostMapping @ResponseStatus(HttpStatus.CREATED) @PreAuthorize(Roles.ADMINS)
    public ProductDto.Response create(@Valid @RequestBody ProductDto.Request r) { return service.create(r); }

    @PutMapping("/{id}") @PreAuthorize(Roles.ADMINS)
    public ProductDto.Response update(@PathVariable Long id, @Valid @RequestBody ProductDto.Request r) { return service.update(id, r); }

    @DeleteMapping("/{id}") @PreAuthorize(Roles.ADMINS)
    public void deactivate(@PathVariable Long id) { service.deactivate(id); }

    @PostMapping(value = "/{id}/image", consumes = "multipart/form-data") @PreAuthorize(Roles.ADMINS)
    public ProductDto.Response image(@PathVariable Long id, @RequestParam("file") MultipartFile file) { return service.uploadImage(id, file); }
}
