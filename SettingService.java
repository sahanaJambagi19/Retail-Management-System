package com.retailmanagement.service;

import com.retailmanagement.exception.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class SettingService {
    public static final Set<String> KEYS = Set.of("store.name", "store.address", "store.gstin", "store.phone", "store.footer", "store.logo",
            "loyalty.points_per_100_spent", "loyalty.point_value", "cashier.max_discount_percent", "expiry.alert_days");
    private final JdbcTemplate jdbc;
    @Value("${app.store.name}") private String defName;
    @Value("${app.store.address}") private String defAddress;
    @Value("${app.store.gstin}") private String defGstin;

    public Map<String, String> all() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("store.name", defName); m.put("store.address", defAddress); m.put("store.gstin", defGstin);
        m.put("store.phone", ""); m.put("store.footer", "Thank you for shopping with us!"); m.put("store.logo", "");
        jdbc.query("select setting_key, setting_value from system_settings", rs -> { m.put(rs.getString(1), rs.getString(2) == null ? "" : rs.getString(2)); });
        return m;
    }

    public String get(String key, String def) { String v = all().get(key); return v == null || v.isBlank() ? def : v; }

    public BigDecimal getDecimal(String key, String def) {
        try { return new BigDecimal(get(key, def)); } catch (NumberFormatException e) { return new BigDecimal(def); }
    }

    @Transactional
    public void update(Map<String, String> values) {
        for (var e : values.entrySet()) {
            if (!KEYS.contains(e.getKey())) throw ApiException.badRequest("UNKNOWN_SETTING", "Unknown setting: " + e.getKey());
            String v = e.getValue() == null ? "" : e.getValue().trim();
            if (v.length() > 500) throw ApiException.badRequest("INVALID_SETTING", "Value too long for " + e.getKey());
            if (e.getKey().matches("loyalty\\..*|cashier\\.max_discount_percent|expiry\\.alert_days")) {
                try { if (new BigDecimal(v).signum() < 0) throw new NumberFormatException(); }
                catch (NumberFormatException ex) { throw ApiException.badRequest("INVALID_SETTING", e.getKey() + " must be a non-negative number"); }
            }
            jdbc.update("insert into system_settings (setting_key, setting_value) values (?, ?) on duplicate key update setting_value = ?", e.getKey(), v, v);
        }
    }
}
