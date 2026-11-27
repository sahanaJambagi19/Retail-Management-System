package com.retailmanagement.service;

import com.retailmanagement.entity.Branch;
import com.retailmanagement.entity.Notification;
import com.retailmanagement.entity.Product;
import com.retailmanagement.enums.NotificationType;
import com.retailmanagement.repository.NotificationRepository;
import com.retailmanagement.security.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
public class NotificationService {
    public static final String OPS = "ADMIN,MANAGER,INVENTORY_STAFF";
    private final NotificationRepository repo;
    private final JdbcTemplate jdbc;

    /** Creates a notification unless an unresolved one with the same dedupe key already exists. */
    @Transactional
    public void notify(NotificationType type, String title, String message, String targetRoles, String dedupeKey) {
        if (dedupeKey != null && repo.existsByDedupeKeyAndResolvedFalse(dedupeKey)) return;
        Notification n = new Notification();
        n.setType(type); n.setTitle(title); n.setMessage(message.length() > 500 ? message.substring(0, 500) : message);
        n.setTargetRole(targetRoles); n.setDedupeKey(dedupeKey);
        repo.save(n);
    }

    @Transactional
    public void resolve(String dedupeKey) { repo.resolve(dedupeKey); }

    /** Called after every stock change: raises or clears low/out-of-stock alerts without duplicating them. */
    @Transactional
    public void checkStock(Product p, Branch b, int qty) {
        String low = "LOW:" + p.getId() + ":" + b.getId(), out = "OUT:" + p.getId() + ":" + b.getId();
        if (qty <= 0) {
            notify(NotificationType.OUT_OF_STOCK, "Out of stock", p.getName() + " (" + p.getSku() + ") is out of stock at " + b.getName(), OPS, out);
            resolve(low);
        } else if (qty <= p.getMinStock()) {
            notify(NotificationType.LOW_STOCK, "Low stock", p.getName() + " (" + p.getSku() + ") has only " + qty + " left at " + b.getName()
                    + " (minimum " + p.getMinStock() + ")", OPS, low);
            resolve(out);
        } else {
            resolve(low); resolve(out);
        }
    }

    private String visibility(AuthUser u, List<Object> args) {
        if (u.has("SUPER_ADMIN")) return "1=1";
        StringBuilder sb = new StringBuilder("(n.target_role is null");
        for (String r : u.roles()) { sb.append(" or find_in_set(?, n.target_role) > 0"); args.add(r); }
        return sb.append(")").toString();
    }

    public Map<String, Object> list(AuthUser u, boolean unreadOnly, int page, int size) {
        List<Object> args = new ArrayList<>(); args.add(u.id());
        String vis = visibility(u, args);
        String where = " where " + vis + (unreadOnly ? " and r.user_id is null" : "");
        String from = " from notifications n left join notification_reads r on r.notification_id = n.id and r.user_id = ?";
        Long total = jdbc.queryForObject("select count(*)" + from + where, Long.class, args.toArray());
        List<Object> a2 = new ArrayList<>(args); a2.add(Math.min(size, 100)); a2.add(page * Math.min(size, 100));
        List<Map<String, Object>> rows = jdbc.queryForList("select n.id, n.type, n.title, n.message, n.created_at as createdAt, (r.user_id is not null) as `read`"
                + from + where + " order by n.id desc limit ? offset ?", a2.toArray());
        rows.forEach(m -> { Object v = m.get("read"); m.put("read", v instanceof Boolean b ? b : ((Number) v).intValue() == 1); });
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("content", rows); out.put("page", page); out.put("size", size); out.put("totalElements", total);
        out.put("totalPages", (int) Math.ceil(total / (double) Math.min(size, 100)));
        return out;
    }

    public long unreadCount(AuthUser u) {
        List<Object> args = new ArrayList<>(); args.add(u.id());
        String vis = visibility(u, args);
        Long c = jdbc.queryForObject("select count(*) from notifications n left join notification_reads r on r.notification_id = n.id and r.user_id = ? where "
                + vis + " and r.user_id is null", Long.class, args.toArray());
        return c == null ? 0 : c;
    }

    @Transactional
    public void markRead(AuthUser u, Long id) {
        jdbc.update("insert ignore into notification_reads (notification_id, user_id) select id, ? from notifications where id = ?", u.id(), id);
    }

    @Transactional
    public void markAllRead(AuthUser u) {
        List<Object> args = new ArrayList<>(); args.add(u.id()); args.add(u.id());
        String vis = visibility(u, args);
        jdbc.update("insert ignore into notification_reads (notification_id, user_id) select n.id, ? from notifications n left join notification_reads r "
                + "on r.notification_id = n.id and r.user_id = ? where r.user_id is null and " + vis, args.toArray());
    }
}
