package com.retailmanagement.controller;

import com.retailmanagement.dto.PageResponse;
import com.retailmanagement.dto.PurchaseDto;
import com.retailmanagement.enums.PurchaseStatus;
import com.retailmanagement.security.Roles;
import com.retailmanagement.service.PdfService;
import com.retailmanagement.service.PurchaseService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/purchases")
@RequiredArgsConstructor
@PreAuthorize(Roles.STOCK)
public class PurchaseController {
    private final PurchaseService service;
    private final PdfService pdf;

    @GetMapping
    public PageResponse<PurchaseDto.Response> list(@RequestParam(required = false) String q, @RequestParam(required = false) PurchaseStatus status,
                                                   @RequestParam(required = false) Long supplierId,
                                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                   @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return service.list(q, status, supplierId, from, to, page, size);
    }

    @GetMapping("/{id}") public PurchaseDto.Response get(@PathVariable Long id) { return service.get(id); }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public PurchaseDto.Response create(@Valid @RequestBody PurchaseDto.Request r) { return service.create(r); }

    @PutMapping("/{id}")
    public PurchaseDto.Response update(@PathVariable Long id, @Valid @RequestBody PurchaseDto.Request r) { return service.update(id, r); }

    @PostMapping("/{id}/order") @PreAuthorize(Roles.MGMT)
    public PurchaseDto.Response order(@PathVariable Long id) { return service.order(id); }

    @PostMapping("/{id}/receive")
    public PurchaseDto.Response receive(@PathVariable Long id, @Valid @RequestBody PurchaseDto.ReceiveRequest r) { return service.receive(id, r); }

    @PostMapping("/{id}/cancel") @PreAuthorize(Roles.MGMT)
    public PurchaseDto.Response cancel(@PathVariable Long id) { return service.cancel(id); }

    @PostMapping("/{id}/payments") @PreAuthorize(Roles.MGMT)
    public PurchaseDto.Response pay(@PathVariable Long id, @Valid @RequestBody PurchaseDto.PaymentRequest r) { return service.pay(id, r.amount()); }

    @GetMapping("/{id}/pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable Long id) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=purchase-" + id + ".pdf").body(pdf.purchasePdf(id));
    }
}
