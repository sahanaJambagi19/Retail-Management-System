package com.retailmanagement.security;

import java.util.Set;

/** Principal placed in the SecurityContext by the JWT filter. */
public record AuthUser(Long id, String username, Long branchId, Set<String> roles) {
    public boolean has(String role) { return roles.contains(role); }
    public boolean hasAny(String... rs) { for (String r : rs) if (roles.contains(r)) return true; return false; }
    /** Management roles can see everyone's data and use unrestricted discounts. */
    public boolean isManagement() { return hasAny("SUPER_ADMIN", "ADMIN", "MANAGER"); }
}
