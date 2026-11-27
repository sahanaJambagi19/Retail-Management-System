package com.retailmanagement.controller;

import com.retailmanagement.dto.InventoryDto;
import com.retailmanagement.dto.PageResponse;
import com.retailmanagement.dto.ProductDto;
import com.retailmanagement.enums.MovementType;
import com.retailmanagement.security.Roles;
import com.retailmanagement.service.InventoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
@PreAuthorize(Roles.STOCK)
public class InventoryController {
    private final InventoryService service;

    @GetMapping
    public PageResponse<InventoryDto.Row> list(@RequestParam(required = false) String q, @RequestParam(defaultValue = "false") boolean lowOnly,
                                               @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size,
                                               @RequestParam(required = false) String sort) {
        return service.browse(q, lowOnly, page, size, sort);
    }

    @GetMapping("/low-stock")
    public PageResponse<InventoryDto.Row> lowStock(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return service.browse(null, true, page, size, null);
    }

    @GetMapping("/valuation") public InventoryDto.Valuation valuation() { return service.valuation(); }

    @GetMapping("/expiring") public List<ProductDto.Response> expiring(@RequestParam(defaultValue = "30") int days) { return service.expiring(days); }

    @GetMapping("/movements")
    public PageResponse<InventoryDto.MovementResponse> movements(@RequestParam(required = false) Long productId, @RequestParam(required = false) MovementType type,
                                                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                                 @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "15") int size) {
        return service.movements(productId, type, from, to, page, size);
    }

    @PostMapping("/adjustments") @ResponseStatus(HttpStatus.CREATED)
    public InventoryDto.Row adjust(@Valid @RequestBody InventoryDto.AdjustRequest r) { return service.adjust(r); }

    @PostMapping("/transfers") @ResponseStatus(HttpStatus.CREATED)
    public InventoryDto.TransferResponse transfer(@Valid @RequestBody InventoryDto.TransferRequest r) { return service.transfer(r); }

    @GetMapping("/transfers")
    public PageResponse<InventoryDto.TransferResponse> transfers(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return service.listTransfers(page, size);
    }
}
