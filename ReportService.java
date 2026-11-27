package com.retailmanagement.service;

import com.retailmanagement.dto.ReportTable;
import com.retailmanagement.exception.ApiException;
import com.retailmanagement.util.PageUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSetMetaData;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Reporting (read-only SQL aggregates, all parameterised).
 * Definitions used consistently:
 *  - VOIDED sales are excluded everywhere.
 *  - Net revenue (ex-tax) = (unit price x qty - discounts) for units NOT returned.
 *  - Cost of goods = unit cost (captured at sale time) x units not returned.
 *  - Gross profit = net revenue - cost of goods. Tax is collected on behalf of the state and is NOT revenue.
 *  - Returns are attributed to the original sale date.
 */
@Service
@RequiredArgsConstructor
public class ReportService {
    private final JdbcTemplate jdbc;
    private final PaymentService payments;
    private static final Set<String> TYPES = Set.of("sales", "profit", "products", "categories", "inventory", "low-stock", "purchases",
            "suppliers", "customers", "payments", "returns", "employees", "stock-audit");

    private ReportTable q(String title, String sql, Object... args) {
        return jdbc.query(sql, rs -> {
            ResultSetMetaData md = rs.getMetaData();
            List<String> cols = new ArrayList<>();
            for (int i = 1; i <= md.getColumnCount(); i++) cols.add(md.getColumnLabel(i));
            List<List<Object>> rows = new ArrayList<>();
            while (rs.next()) {
                List<Object> row = new ArrayList<>();
                for (int i = 1; i <= cols.size(); i++) { Object v = rs.getObject(i); row.add(v instanceof java.sql.Timestamp ts ? ts.toLocalDateTime().toString().replace('T', ' ') : v); }
                rows.add(row);
            }
            return new ReportTable(title, cols, rows);
        }, args);
    }

    private static String period(String groupBy) {
        return switch (groupBy == null ? "day" : groupBy) {
            case "day" -> "DATE(s.created_at)";
            case "week" -> "DATE_FORMAT(s.created_at, '%x-W%v')";
            case "month" -> "DATE_FORMAT(s.created_at, '%Y-%m')";
            case "year" -> "YEAR(s.created_at)";
            default -> throw ApiException.badRequest("INVALID_GROUP", "groupBy must be day, week, month or year");
        };
    }

    @Transactional(readOnly = true)
    public ReportTable run(String type, LocalDate fromD, LocalDate toD, String groupBy) {
        if (!TYPES.contains(type)) throw ApiException.notFound("Report '" + type + "'");
        if (fromD != null && toD != null && toD.isBefore(fromD)) throw ApiException.badRequest("INVALID_RANGE", "End date is before start date");
        LocalDate from0 = fromD == null ? LocalDate.now().withDayOfMonth(1) : fromD, to0 = toD == null ? LocalDate.now() : toD;
        LocalDateTime f = from0.atStartOfDay(), t = to0.plusDays(1).atStartOfDay();
        String P = period(groupBy);
        return switch (type) {
            case "sales" -> q("Sales report (" + (groupBy == null ? "day" : groupBy) + ")", """
                select %s as `Period`, count(*) as `Invoices`, round(sum(s.subtotal),2) as `Gross sales`, round(sum(s.discount_total),2) as `Discounts`,
                       round(sum(s.tax_total),2) as `Tax`, round(sum(s.grand_total),2) as `Billed total`
                from sales s where s.created_at >= ? and s.created_at < ? and s.status <> 'VOIDED' group by `Period` order by `Period`
                """.formatted(P), f, t);
            case "profit" -> q("Profit & revenue (" + (groupBy == null ? "day" : groupBy) + ")", """
                select %s as `Period`,
                  round(sum(si.unit_price*si.quantity),2) as `Gross sales`,
                  round(sum(si.discount_amount),2) as `Discounts`,
                  round(sum((si.unit_price*si.quantity - si.discount_amount)*si.returned_quantity/si.quantity),2) as `Returns (ex-tax)`,
                  round(sum((si.unit_price*si.quantity - si.discount_amount)*(si.quantity-si.returned_quantity)/si.quantity),2) as `Net revenue`,
                  round(sum(si.tax_amount*(si.quantity-si.returned_quantity)/si.quantity),2) as `Tax collected`,
                  round(sum(si.unit_cost*(si.quantity-si.returned_quantity)),2) as `Cost of goods`,
                  round(sum((si.unit_price*si.quantity - si.discount_amount)*(si.quantity-si.returned_quantity)/si.quantity - si.unit_cost*(si.quantity-si.returned_quantity)),2) as `Gross profit`
                from sale_items si join sales s on s.id = si.sale_id
                where s.created_at >= ? and s.created_at < ? and s.status <> 'VOIDED' group by `Period` order by `Period`
                """.formatted(P), f, t);
            case "products" -> q("Product-wise sales", """
                select p.sku as `SKU`, p.name as `Product`, sum(si.quantity) as `Units sold`, sum(si.returned_quantity) as `Units returned`,
                  round(sum(si.line_total),2) as `Sales (incl. tax)`,
                  round(sum((si.unit_price*si.quantity - si.discount_amount)*(si.quantity-si.returned_quantity)/si.quantity - si.unit_cost*(si.quantity-si.returned_quantity)),2) as `Gross profit`
                from sale_items si join sales s on s.id = si.sale_id join products p on p.id = si.product_id
                where s.created_at >= ? and s.created_at < ? and s.status <> 'VOIDED' group by p.id, p.sku, p.name order by `Units sold` desc
                """, f, t);
            case "categories" -> q("Category-wise sales", """
                select c.name as `Category`, sum(si.quantity) as `Units sold`, round(sum(si.line_total),2) as `Sales (incl. tax)`,
                  round(sum((si.unit_price*si.quantity - si.discount_amount)*(si.quantity-si.returned_quantity)/si.quantity - si.unit_cost*(si.quantity-si.returned_quantity)),2) as `Gross profit`
                from sale_items si join sales s on s.id = si.sale_id join products p on p.id = si.product_id join categories c on c.id = p.category_id
                where s.created_at >= ? and s.created_at < ? and s.status <> 'VOIDED' group by c.id, c.name order by `Sales (incl. tax)` desc
                """, f, t);
            case "inventory" -> q("Inventory valuation (current)", """
                select p.sku as `SKU`, p.name as `Product`, c.name as `Category`, b.name as `Branch`, i.quantity as `Quantity`, p.min_stock as `Min stock`,
                  case when i.quantity <= 0 then 'OUT' when i.quantity <= p.min_stock then 'LOW' else 'OK' end as `Status`,
                  p.purchase_price as `Unit cost`, round(i.quantity*p.purchase_price,2) as `Cost value`, round(i.quantity*p.selling_price,2) as `Retail value`
                from inventory i join products p on p.id = i.product_id join categories c on c.id = p.category_id join branches b on b.id = i.branch_id
                where p.status = 'ACTIVE' order by p.name
                """);
            case "low-stock" -> q("Low-stock report (current)", """
                select p.sku as `SKU`, p.name as `Product`, b.name as `Branch`, i.quantity as `Quantity`, p.min_stock as `Min stock`,
                  case when i.quantity <= 0 then 'OUT' else 'LOW' end as `Status`
                from inventory i join products p on p.id = i.product_id join branches b on b.id = i.branch_id
                where p.status = 'ACTIVE' and i.quantity <= p.min_stock order by i.quantity, p.name
                """);
            case "purchases" -> q("Purchase report", """
                select p.purchase_no as `PO number`, s.company_name as `Supplier`, p.created_at as `Date`, p.status as `Status`, p.subtotal as `Subtotal`,
                  p.tax_total as `Tax`, p.total_amount as `Total`, p.amount_paid as `Paid`, p.total_amount - p.amount_paid as `Balance`
                from purchases p join suppliers s on s.id = p.supplier_id where p.created_at >= ? and p.created_at < ? order by p.created_at desc
                """, f, t);
            case "suppliers" -> q("Supplier report", """
                select s.company_name as `Supplier`, count(p.id) as `Orders`, coalesce(sum(p.total_amount),0) as `Total ordered`,
                  coalesce(sum(p.amount_paid),0) as `Paid`, coalesce(sum(p.total_amount - p.amount_paid),0) as `Outstanding`
                from suppliers s left join purchases p on p.supplier_id = s.id and p.status not in ('DRAFT','CANCELLED') and p.created_at >= ? and p.created_at < ?
                group by s.id, s.company_name order by `Total ordered` desc
                """, f, t);
            case "customers" -> q("Customer purchase report", """
                select c.full_name as `Customer`, c.phone as `Phone`, count(s.id) as `Orders`, coalesce(round(sum(s.grand_total),2),0) as `Total spent`,
                  coalesce(round(sum(s.discount_total),2),0) as `Discounts`, c.loyalty_points as `Loyalty points`
                from customers c join sales s on s.customer_id = c.id and s.status <> 'VOIDED' and s.created_at >= ? and s.created_at < ?
                group by c.id, c.full_name, c.phone, c.loyalty_points order by `Total spent` desc
                """, f, t);
            case "payments" -> {
                ReportTable pt = null;
                List<Map<String, Object>> rows = payments.summary(from0, to0);
                List<List<Object>> out = new ArrayList<>();
                rows.forEach(r -> out.add(List.of(r.get("method"), r.get("payments"), r.get("collected"), r.get("refunded"), r.get("net"))));
                yield new ReportTable("Payment report", List.of("Method", "Payments", "Collected", "Refunded", "Net"), out);
            }
            case "returns" -> q("Returns & refunds", """
                select r.return_no as `Return`, s.invoice_no as `Invoice`, r.created_at as `Date`, u.full_name as `Processed by`, r.reason as `Reason`,
                  (select group_concat(distinct rf.method) from refunds rf where rf.return_id = r.id) as `Refund method`, r.total_refund as `Refund total`
                from sale_returns r join sales s on s.id = r.sale_id join users u on u.id = r.processed_by
                where r.created_at >= ? and r.created_at < ? order by r.created_at desc
                """, f, t);
            case "employees" -> q("Employee sales report", """
                select u.full_name as `Employee`, u.username as `Username`, count(s.id) as `Invoices`, coalesce(round(sum(s.grand_total),2),0) as `Billed total`,
                  coalesce(round(avg(s.grand_total),2),0) as `Average invoice`, coalesce(round(sum(s.discount_total),2),0) as `Discounts given`
                from users u join sales s on s.cashier_id = u.id and s.status <> 'VOIDED' and s.created_at >= ? and s.created_at < ?
                group by u.id, u.full_name, u.username order by `Billed total` desc
                """, f, t);
            default -> q("Stock audit (movements)", """
                select m.created_at as `Date`, p.sku as `SKU`, p.name as `Product`, m.movement_type as `Type`, m.previous_quantity as `Previous`,
                  m.changed_quantity as `Change`, m.new_quantity as `New`, u.username as `User`, m.reference_type as `Ref type`, m.reference_id as `Ref id`, m.remarks as `Remarks`
                from stock_movements m join products p on p.id = m.product_id join users u on u.id = m.user_id
                where m.created_at >= ? and m.created_at < ? order by m.created_at desc, m.id desc
                """, f, t);
        };
    }

    /** Headline numbers for a period (used by the Sales and Reports pages). */
    @Transactional(readOnly = true)
    public Map<String, Object> summary(LocalDate from, LocalDate to) {
        LocalDateTime f = PageUtil.from(from == null ? LocalDate.now() : from), t = PageUtil.to(to == null ? LocalDate.now() : to);
        Map<String, Object> m = new LinkedHashMap<>(jdbc.queryForMap("""
            select count(*) as invoices, coalesce(round(sum(grand_total),2),0) as billedTotal, coalesce(round(sum(discount_total),2),0) as discounts,
                   coalesce(round(sum(tax_total),2),0) as tax
            from sales where created_at >= ? and created_at < ? and status <> 'VOIDED'""", f, t));
        m.putAll(jdbc.queryForMap("""
            select coalesce(round(sum((si.unit_price*si.quantity - si.discount_amount)*(si.quantity-si.returned_quantity)/si.quantity),2),0) as netRevenue,
                   coalesce(round(sum(si.unit_cost*(si.quantity-si.returned_quantity)),2),0) as costOfGoods
            from sale_items si join sales s on s.id = si.sale_id where s.created_at >= ? and s.created_at < ? and s.status <> 'VOIDED'""", f, t));
        m.put("refunds", jdbc.queryForObject("select coalesce(round(sum(total_refund),2),0) from sale_returns where created_at >= ? and created_at < ?", Object.class, f, t));
        java.math.BigDecimal rev = new java.math.BigDecimal(m.get("netRevenue").toString()), cogs = new java.math.BigDecimal(m.get("costOfGoods").toString());
        m.put("grossProfit", rev.subtract(cogs));
        return m;
    }
}
