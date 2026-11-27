package com.retailmanagement.service;

import com.retailmanagement.dto.PageResponse;
import com.retailmanagement.dto.SaleDto;
import com.retailmanagement.entity.Payment;
import com.retailmanagement.enums.PaymentMethod;
import com.retailmanagement.exception.ApiException;
import com.retailmanagement.repository.PaymentRepository;
import com.retailmanagement.util.PageUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class PaymentService {
    private final PaymentRepository payments;
    private final JdbcTemplate jdbc;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public PageResponse<SaleDto.PaymentResponse> list(String q, PaymentMethod method, String status, LocalDate from, LocalDate to, int page, int size) {
        return PageResponse.of(payments.search(PageUtil.like(q), method, status == null || status.isBlank() ? null : status, PageUtil.from(from), PageUtil.to(to),
                PageUtil.of(page, size, "createdAt,desc", Set.of("createdAt", "amount", "id"), "createdAt,desc")), SaleDto.PaymentResponse::from);
    }

    @Transactional(readOnly = true)
    public SaleDto.PaymentResponse get(Long id) { return SaleDto.PaymentResponse.from(payments.findById(id).orElseThrow(() -> ApiException.notFound("Payment"))); }

    /** Daily/period summary by method: collected (excluding voided sales) and refunded. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> summary(LocalDate from, LocalDate to) {
        return jdbc.queryForList("""
            select m.method, coalesce(c.cnt,0) as payments, coalesce(c.amt,0) as collected, coalesce(r.amt,0) as refunded,
                   coalesce(c.amt,0) - coalesce(r.amt,0) as net
            from (select 'CASH' method union select 'CARD' union select 'UPI' union select 'BANK_TRANSFER') m
            left join (select p.method, count(*) cnt, sum(p.amount) amt from payments p join sales s on s.id = p.sale_id
                       where p.created_at >= ? and p.created_at < ? and s.status <> 'VOIDED' group by p.method) c on c.method = m.method
            left join (select method, sum(amount) amt from refunds where created_at >= ? and created_at < ? group by method) r on r.method = m.method
            order by m.method
            """, PageUtil.from(from), PageUtil.to(to), PageUtil.from(from), PageUtil.to(to));
    }

    /**
     * There is no payment gateway in this system, so card/UPI/bank payments are only RECORDED by the cashier.
     * A manager can mark one as manually confirmed (e.g. after checking the bank statement).
     */
    @Transactional
    public SaleDto.PaymentResponse confirm(Long id) {
        Payment p = payments.findById(id).orElseThrow(() -> ApiException.notFound("Payment"));
        if (p.getMethod() == PaymentMethod.CASH) throw ApiException.badRequest("NOT_APPLICABLE", "Cash payments need no confirmation");
        p.setVerification("MANUALLY_CONFIRMED");
        audit.log("PAYMENT_CONFIRMED", "Payment", id, "Invoice " + p.getSale().getInvoiceNo() + " ref " + p.getReferenceNo());
        return SaleDto.PaymentResponse.from(p);
    }
}
