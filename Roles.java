package com.retailmanagement.security;

/** SpEL expressions for @PreAuthorize. */
public final class Roles {
    private Roles() { }
    public static final String ADMINS = "hasAnyRole('SUPER_ADMIN','ADMIN')";
    public static final String MGMT = "hasAnyRole('SUPER_ADMIN','ADMIN','MANAGER')";
    public static final String STOCK = "hasAnyRole('SUPER_ADMIN','ADMIN','MANAGER','INVENTORY_STAFF')";
    public static final String SELLERS = "hasAnyRole('SUPER_ADMIN','ADMIN','MANAGER','CASHIER')";
    public static final String SUPER = "hasRole('SUPER_ADMIN')";
}
