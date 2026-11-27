package com.retailmanagement.controller;

import com.retailmanagement.dto.*;
import com.retailmanagement.enums.PaymentMethod;
import com.retailmanagement.enums.SaleStatus;
import com.retailmanagement.security.Roles;
import com.retailmanagement.service.*;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** POS, sales, invoices, payments and returns endpoints. */
@RestController
@RequiredArgsConstructor
public class SalesController {
    private final SaleService sales;
    private final PaymentService payments;
    private final ReturnService returns;
    private final PdfService pdf;
    private final SettingService settings;

    // ----- POS -----
    @PostMapping("/api/pos/quote") @PreAuthorize(Roles.SELLERS)
    public SaleDto.Quote quote(@Valid @RequestBody SaleDto.CheckoutRequest r) { return sales.quote(r); }

    @PostMapping("/api/sales/checkout") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize(Roles.SELLERS)
    public SaleDto.SaleResponse checkout(@Valid @RequestBody SaleDto.CheckoutRequest r) { return sales.checkout(r); }

    // ----- sales -----
    @GetMapping("/api/sales") @PreAuthorize(Roles.SELLERS)
    public PageResponse<SaleDto.SaleSummary> list(@RequestParam(required = false) String q,
                                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                  @RequestParam(required = false) Long cashierId, @RequestParam(required = false) SaleStatus status,
                                                  @RequestParam(required = false) Long customerId, @RequestParam(required = false) PaymentMethod method,
                                                  @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return sales.search(q, from, to, cashierId, status, customerId, method, page, size);
    }

    @GetMapping("/api/sales/{id}") @PreAuthorize(Roles.SELLERS)
    public SaleDto.SaleResponse get(@PathVariable Long id) { return sales.get(id); }

    @GetMapping("/api/sales/by-invoice/{invoiceNo}") @PreAuthorize(Roles.SELLERS)
    public SaleDto.SaleResponse byInvoice(@PathVariable String invoiceNo) { return sales.getByInvoice(invoiceNo); }

    @PostMapping("/api/sales/{id}/void") @PreAuthorize(Roles.MGMT)
    public SaleDto.SaleResponse voidSale(@PathVariable Long id, @Valid @RequestBody SaleDto.VoidRequest r) { return sales.voidSale(id, r.reason()); }

    // ----- invoices -----
    @GetMapping("/api/invoices/{saleId}") @PreAuthorize(Roles.SELLERS)
    public Map<String, Object> invoice(@PathVariable Long saleId) {
        Map<String, Object> m = new LinkedHashMap<>();
        Map<String, String> st = settings.all();
        m.put("store", Map.of("name", st.get("store.name"), "address", st.get("store.address"), "gstin", st.get("store.gstin"), "phone", st.get("store.phone"),
                "footer", st.get("store.footer"), "logoUrl", st.get("store.logo").isBlank() ? "" : "/uploads/" + st.get("store.logo")));
        m.put("sale", sales.get(saleId));
        return m;
    }

    @GetMapping("/api/invoices/{saleId}/pdf") @PreAuthorize(Roles.SELLERS)
    public ResponseEntity<byte[]> invoicePdf(@PathVariable Long saleId) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=invoice-" + saleId + ".pdf").body(pdf.invoicePdf(saleId));
    }

    // ----- payments -----
    @GetMapping("/api/payments") @PreAuthorize(Roles.MGMT)
    public PageResponse<SaleDto.PaymentResponse> payments(@RequestParam(required = false) String q, @RequestParam(required = false) PaymentMethod method,
                                                          @RequestParam(required = false) String status,
                                                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                          @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return payments.list(q, method, status, from, to, page, size);
    }

    @GetMapping("/api/payments/summary") @PreAuthorize(Roles.MGMT)
    public List<Map<String, Object>> paymentSummary(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return payments.summary(from == null ? LocalDate.now() : from, to == null ? LocalDate.now() : to);
    }

    @GetMapping("/api/payments/{id}") @PreAuthorize(Roles.MGMT)
    public SaleDto.PaymentResponse payment(@PathVariable Long id) { return payments.get(id); }

    @PostMapping("/api/payments/{id}/confirm") @PreAuthorize(Roles.MGMT)
    public SaleDto.PaymentResponse confirm(@PathVariable Long id) { return payments.confirm(id); }

    // ----- returns -----
    @GetMapping("/api/returns") @PreAuthorize(Roles.MGMT)
    public PageResponse<ReturnDto.Response> returns(@RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return returns.list(q, page, size);
    }

    @GetMapping("/api/returns/{id}") @PreAuthorize(Roles.MGMT)
    public ReturnDto.Response returnById(@PathVariable Long id) { return returns.get(id); }

    @PostMapping("/api/returns") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize(Roles.MGMT)
    public ReturnDto.Response processReturn(@Valid @RequestBody ReturnDto.Request r) { return returns.process(r); }
}
