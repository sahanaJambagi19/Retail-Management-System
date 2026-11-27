package com.retailmanagement.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Every figure comes straight from the database; VOIDED sales are excluded from revenue. */
@Service
@RequiredArgsConstructor
public class DashboardService {
    private final JdbcTemplate jdbc;

    private Object one(String sql, Object... a) { return jdbc.queryForObject(sql, Object.class, a); }

    @Transactional(readOnly = true)
    public Map<String, Object> dashboard() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalRevenue", one("select coalesce(round(sum(grand_total),2),0) from sales where status <> 'VOIDED'"));
        m.put("todaySales", one("select coalesce(round(sum(grand_total),2),0) from sales where status <> 'VOIDED' and created_at >= ?", LocalDate.now().atStartOfDay()));
        m.put("todayOrders", one("select count(*) from sales where status <> 'VOIDED' and created_at >= ?", LocalDate.now().atStartOfDay()));
        m.put("totalOrders", one("select count(*) from sales where status <> 'VOIDED'"));
        m.put("totalProducts", one("select count(*) from products where status = 'ACTIVE'"));
        m.put("totalCustomers", one("select count(*) from customers where active = 1"));
        m.put("totalSuppliers", one("select count(*) from suppliers where status = 'ACTIVE'"));
        m.put("totalEmployees", one("select count(*) from employees where active = 1"));
        m.put("pendingPurchases", one("select count(*) from purchases where status in ('DRAFT','ORDERED','PARTIALLY_RECEIVED')"));
        Map<String, Object> stock = jdbc.queryForMap("""
            select coalesce(sum(case when t.q <= 0 then 1 else 0 end),0) as outOfStock,
                   coalesce(sum(case when t.q > 0 and t.q <= t.min_stock then 1 else 0 end),0) as lowStock
            from (select p.id, p.min_stock, coalesce(sum(i.quantity),0) q from products p left join inventory i on i.product_id = p.id
                  where p.status = 'ACTIVE' group by p.id, p.min_stock) t""");
        m.putAll(stock);
        m.put("recentTransactions", jdbc.queryForList("""
            select s.id, s.invoice_no as invoiceNo, s.created_at as createdAt, coalesce(c.full_name,'Guest') as customer, s.grand_total as total, s.status
            from sales s left join customers c on c.id = s.customer_id order by s.id desc limit 8"""));
        m.put("topProducts", jdbc.queryForList("""
            select p.name as label, sum(si.quantity) as value from sale_items si join sales s on s.id = si.sale_id join products p on p.id = si.product_id
            where s.status <> 'VOIDED' and s.created_at >= ? group by p.id, p.name order by value desc limit 5""", LocalDate.now().minusDays(30).atStartOfDay()));
        m.put("dailySales", jdbc.queryForList("""
            select DATE_FORMAT(created_at,'%d %b') as label, round(sum(grand_total),2) as value from sales
            where status <> 'VOIDED' and created_at >= ? group by DATE(created_at), DATE_FORMAT(created_at,'%d %b') order by DATE(created_at)""", LocalDate.now().minusDays(13).atStartOfDay()));
        m.put("monthlyRevenue", jdbc.queryForList("""
            select DATE_FORMAT(created_at,'%Y-%m') as label, round(sum(grand_total),2) as value from sales
            where status <> 'VOIDED' and created_at >= ? group by DATE_FORMAT(created_at,'%Y-%m') order by label""", LocalDate.now().withDayOfMonth(1).minusMonths(11).atStartOfDay()));
        m.put("categoryDistribution", jdbc.queryForList("""
            select c.name as label, round(sum(si.line_total),2) as value from sale_items si join sales s on s.id = si.sale_id
            join products p on p.id = si.product_id join categories c on c.id = p.category_id where s.status <> 'VOIDED' group by c.id, c.name order by value desc"""));
        m.put("paymentDistribution", jdbc.queryForList("""
            select p.method as label, round(sum(p.amount),2) as value from payments p join sales s on s.id = p.sale_id where s.status <> 'VOIDED' group by p.method"""));
        return m;
    }
}
