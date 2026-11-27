-- Retail Management System: MySQL 8 schema
-- Run:  mysql -u root -p < db/schema.sql
-- NOTE: no user accounts or passwords are seeded here. The first SUPER_ADMIN is
-- created by the application at startup from BOOTSTRAP_ADMIN_* environment variables.

CREATE DATABASE IF NOT EXISTS retail_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE retail_db;

-- ===================== SECURITY / USERS =====================
CREATE TABLE roles (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(30) NOT NULL UNIQUE,   -- SUPER_ADMIN, ADMIN, MANAGER, CASHIER, INVENTORY_STAFF
  description VARCHAR(200)
) ENGINE=InnoDB;

CREATE TABLE branches (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(20) NOT NULL UNIQUE,
  name VARCHAR(120) NOT NULL,
  address VARCHAR(300),
  phone VARCHAR(20),
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB;

CREATE TABLE users (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(50) NOT NULL UNIQUE,
  email VARCHAR(150) NOT NULL UNIQUE,
  password_hash VARCHAR(100) NOT NULL,            -- BCrypt only
  full_name VARCHAR(120) NOT NULL,
  phone VARCHAR(20),
  branch_id BIGINT,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  failed_login_attempts INT NOT NULL DEFAULT 0,
  locked_until DATETIME(6),
  last_login_at DATETIME(6),
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_users_branch FOREIGN KEY (branch_id) REFERENCES branches(id)
) ENGINE=InnoDB;

CREATE TABLE user_roles (
  user_id BIGINT NOT NULL,
  role_id BIGINT NOT NULL,
  PRIMARY KEY (user_id, role_id),
  CONSTRAINT fk_ur_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  CONSTRAINT fk_ur_role FOREIGN KEY (role_id) REFERENCES roles(id)
) ENGINE=InnoDB;

CREATE TABLE employees (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  employee_code VARCHAR(30) NOT NULL UNIQUE,
  user_id BIGINT UNIQUE,
  branch_id BIGINT NOT NULL,
  designation VARCHAR(80),
  hire_date DATE,
  salary DECIMAL(12,2),
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_emp_user FOREIGN KEY (user_id) REFERENCES users(id),
  CONSTRAINT fk_emp_branch FOREIGN KEY (branch_id) REFERENCES branches(id)
) ENGINE=InnoDB;

CREATE TABLE refresh_tokens (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  token_hash CHAR(64) NOT NULL UNIQUE,            -- SHA-256 of the token; raw token never stored
  family_id CHAR(36) NOT NULL,                    -- rotation family, revoked together on reuse
  expires_at DATETIME(6) NOT NULL,
  revoked BOOLEAN NOT NULL DEFAULT FALSE,
  replaced_by_hash CHAR(64),
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  INDEX idx_rt_user (user_id),
  INDEX idx_rt_family (family_id),
  CONSTRAINT fk_rt_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE password_reset_tokens (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  token_hash CHAR(64) NOT NULL UNIQUE,
  expires_at DATETIME(6) NOT NULL,
  used BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_prt_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- ===================== CATALOG =====================
CREATE TABLE categories (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(100) NOT NULL UNIQUE,
  description VARCHAR(300),
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB;

CREATE TABLE brands (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(100) NOT NULL UNIQUE,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB;

CREATE TABLE products (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(200) NOT NULL,
  sku VARCHAR(60) NOT NULL UNIQUE,
  barcode VARCHAR(60) UNIQUE,
  description TEXT,
  category_id BIGINT NOT NULL,
  brand_id BIGINT,
  purchase_price DECIMAL(12,2) NOT NULL,
  selling_price DECIMAL(12,2) NOT NULL,
  tax_percent DECIMAL(5,2) NOT NULL DEFAULT 0,
  min_stock INT NOT NULL DEFAULT 0,
  unit VARCHAR(20) NOT NULL DEFAULT 'PCS',
  image_path VARCHAR(300),
  perishable BOOLEAN NOT NULL DEFAULT FALSE,
  expiry_date DATE,
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',     -- ACTIVE, INACTIVE
  version BIGINT NOT NULL DEFAULT 0,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  CONSTRAINT chk_prod_sell CHECK (selling_price > 0),
  CONSTRAINT chk_prod_buy CHECK (purchase_price >= 0),
  CONSTRAINT chk_prod_tax CHECK (tax_percent BETWEEN 0 AND 100),
  INDEX idx_prod_name (name),
  INDEX idx_prod_category (category_id),
  INDEX idx_prod_status (status),
  CONSTRAINT fk_prod_cat FOREIGN KEY (category_id) REFERENCES categories(id),
  CONSTRAINT fk_prod_brand FOREIGN KEY (brand_id) REFERENCES brands(id)
) ENGINE=InnoDB;

-- ===================== INVENTORY =====================
-- Current stock is NOT stored on products. It is inventory.quantity per branch
-- (the single source of truth); product-level stock = SUM over branches.
CREATE TABLE inventory (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  product_id BIGINT NOT NULL,
  branch_id BIGINT NOT NULL,
  quantity INT NOT NULL DEFAULT 0,
  version BIGINT NOT NULL DEFAULT 0,               -- optimistic lock; hot paths also use SELECT ... FOR UPDATE
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uq_inv_product_branch (product_id, branch_id),
  CONSTRAINT chk_inv_qty CHECK (quantity >= 0),    -- DB-level guard: stock can never go negative
  CONSTRAINT fk_inv_prod FOREIGN KEY (product_id) REFERENCES products(id),
  CONSTRAINT fk_inv_branch FOREIGN KEY (branch_id) REFERENCES branches(id)
) ENGINE=InnoDB;

CREATE TABLE stock_movements (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  product_id BIGINT NOT NULL,
  branch_id BIGINT NOT NULL,
  previous_quantity INT NOT NULL,
  changed_quantity INT NOT NULL,                   -- signed
  new_quantity INT NOT NULL,
  movement_type VARCHAR(30) NOT NULL,              -- PURCHASE_RECEIPT, SALE, RETURN_RESTOCK, ADJUSTMENT, DAMAGE, EXPIRED, TRANSFER_IN, TRANSFER_OUT
  reference_type VARCHAR(30),
  reference_id BIGINT,
  user_id BIGINT NOT NULL,
  remarks VARCHAR(300),
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  INDEX idx_sm_product (product_id, created_at),
  INDEX idx_sm_type (movement_type),
  INDEX idx_sm_ref (reference_type, reference_id),
  CONSTRAINT fk_sm_prod FOREIGN KEY (product_id) REFERENCES products(id),
  CONSTRAINT fk_sm_branch FOREIGN KEY (branch_id) REFERENCES branches(id),
  CONSTRAINT fk_sm_user FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE stock_transfers (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  transfer_no VARCHAR(30) NOT NULL UNIQUE,
  from_branch_id BIGINT NOT NULL,
  to_branch_id BIGINT NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'COMPLETED', -- PENDING, COMPLETED, CANCELLED
  created_by BIGINT NOT NULL,
  remarks VARCHAR(300),
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT chk_st_diff CHECK (from_branch_id <> to_branch_id),
  CONSTRAINT fk_st_from FOREIGN KEY (from_branch_id) REFERENCES branches(id),
  CONSTRAINT fk_st_to FOREIGN KEY (to_branch_id) REFERENCES branches(id),
  CONSTRAINT fk_st_user FOREIGN KEY (created_by) REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE stock_transfer_items (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  transfer_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  quantity INT NOT NULL,
  CONSTRAINT chk_sti_qty CHECK (quantity > 0),
  CONSTRAINT fk_sti_tr FOREIGN KEY (transfer_id) REFERENCES stock_transfers(id),
  CONSTRAINT fk_sti_prod FOREIGN KEY (product_id) REFERENCES products(id)
) ENGINE=InnoDB;

-- ===================== PARTIES =====================
CREATE TABLE suppliers (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  company_name VARCHAR(150) NOT NULL,
  contact_person VARCHAR(100),
  email VARCHAR(150),
  phone VARCHAR(20),
  address VARCHAR(300),
  gst_number VARCHAR(20),
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  INDEX idx_sup_name (company_name)
) ENGINE=InnoDB;

CREATE TABLE customers (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  full_name VARCHAR(120) NOT NULL,
  email VARCHAR(150) UNIQUE,
  phone VARCHAR(20) UNIQUE,
  loyalty_points INT NOT NULL DEFAULT 0,
  discount_percent DECIMAL(5,2) NOT NULL DEFAULT 0, -- customer-specific discount
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  CONSTRAINT chk_cust_points CHECK (loyalty_points >= 0),
  INDEX idx_cust_name (full_name)
) ENGINE=InnoDB;
-- total purchases is derived from sales (SUM), not stored.

CREATE TABLE customer_addresses (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  customer_id BIGINT NOT NULL,
  line1 VARCHAR(200) NOT NULL,
  line2 VARCHAR(200),
  city VARCHAR(80),
  state VARCHAR(80),
  postal_code VARCHAR(12),
  is_default BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT fk_ca_cust FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- ===================== PURCHASING =====================
CREATE TABLE purchases (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  purchase_no VARCHAR(30) NOT NULL UNIQUE,
  supplier_id BIGINT NOT NULL,
  branch_id BIGINT NOT NULL,
  status VARCHAR(25) NOT NULL DEFAULT 'DRAFT',     -- DRAFT, ORDERED, PARTIALLY_RECEIVED, RECEIVED, CANCELLED
  subtotal DECIMAL(14,2) NOT NULL DEFAULT 0,       -- recomputed from items in the service on every change
  tax_total DECIMAL(14,2) NOT NULL DEFAULT 0,
  total_amount DECIMAL(14,2) NOT NULL DEFAULT 0,
  amount_paid DECIMAL(14,2) NOT NULL DEFAULT 0,    -- supplier outstanding = total_amount - amount_paid
  approved_by BIGINT,
  created_by BIGINT NOT NULL,
  expected_date DATE,
  remarks VARCHAR(300),
  version BIGINT NOT NULL DEFAULT 0,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  INDEX idx_pur_status (status),
  INDEX idx_pur_supplier (supplier_id),
  CONSTRAINT fk_pur_sup FOREIGN KEY (supplier_id) REFERENCES suppliers(id),
  CONSTRAINT fk_pur_branch FOREIGN KEY (branch_id) REFERENCES branches(id),
  CONSTRAINT fk_pur_creator FOREIGN KEY (created_by) REFERENCES users(id),
  CONSTRAINT fk_pur_approver FOREIGN KEY (approved_by) REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE purchase_items (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  purchase_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  quantity_ordered INT NOT NULL,
  quantity_received INT NOT NULL DEFAULT 0,        -- receiving is capped at quantity_ordered
  unit_price DECIMAL(12,2) NOT NULL,
  tax_percent DECIMAL(5,2) NOT NULL DEFAULT 0,
  CONSTRAINT chk_pi_ordered CHECK (quantity_ordered > 0),
  CONSTRAINT chk_pi_received CHECK (quantity_received >= 0 AND quantity_received <= quantity_ordered),
  CONSTRAINT chk_pi_price CHECK (unit_price >= 0),
  CONSTRAINT fk_pi_pur FOREIGN KEY (purchase_id) REFERENCES purchases(id) ON DELETE CASCADE,
  CONSTRAINT fk_pi_prod FOREIGN KEY (product_id) REFERENCES products(id)
) ENGINE=InnoDB;

-- ===================== SALES =====================
CREATE TABLE invoice_sequences (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  branch_id BIGINT NOT NULL,
  seq_year INT NOT NULL,
  last_number BIGINT NOT NULL DEFAULT 0,
  UNIQUE KEY uq_invseq (branch_id, seq_year),     -- row is locked FOR UPDATE to issue the next number
  CONSTRAINT fk_invseq_branch FOREIGN KEY (branch_id) REFERENCES branches(id)
) ENGINE=InnoDB;

CREATE TABLE coupons (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(40) NOT NULL UNIQUE,
  description VARCHAR(200),
  discount_type VARCHAR(15) NOT NULL,              -- PERCENTAGE, FIXED
  discount_value DECIMAL(12,2) NOT NULL,
  min_purchase DECIMAL(12,2) NOT NULL DEFAULT 0,
  max_discount DECIMAL(12,2),
  valid_from DATETIME NOT NULL,
  valid_until DATETIME NOT NULL,
  usage_limit INT,
  used_count INT NOT NULL DEFAULT 0,
  customer_id BIGINT,                              -- NULL = any customer
  active BOOLEAN NOT NULL DEFAULT TRUE,
  version BIGINT NOT NULL DEFAULT 0,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  CONSTRAINT chk_cpn_value CHECK (discount_value > 0),
  CONSTRAINT chk_cpn_dates CHECK (valid_until > valid_from),
  CONSTRAINT fk_cpn_cust FOREIGN KEY (customer_id) REFERENCES customers(id)
) ENGINE=InnoDB;

CREATE TABLE discounts (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(120) NOT NULL,
  discount_type VARCHAR(15) NOT NULL,              -- PERCENTAGE, FIXED
  discount_value DECIMAL(12,2) NOT NULL,
  category_id BIGINT,
  product_id BIGINT,
  valid_from DATETIME NOT NULL,
  valid_until DATETIME NOT NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT chk_disc_value CHECK (discount_value > 0),
  CONSTRAINT fk_disc_cat FOREIGN KEY (category_id) REFERENCES categories(id),
  CONSTRAINT fk_disc_prod FOREIGN KEY (product_id) REFERENCES products(id)
) ENGINE=InnoDB;

CREATE TABLE sales (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  invoice_no VARCHAR(30) NOT NULL UNIQUE,
  branch_id BIGINT NOT NULL,
  customer_id BIGINT,                              -- NULL = guest checkout
  cashier_id BIGINT NOT NULL,
  coupon_id BIGINT,
  status VARCHAR(25) NOT NULL DEFAULT 'COMPLETED', -- COMPLETED, PARTIALLY_RETURNED, RETURNED, VOIDED
  subtotal DECIMAL(14,2) NOT NULL,                 -- immutable snapshot written once at checkout
  discount_total DECIMAL(14,2) NOT NULL DEFAULT 0,
  tax_total DECIMAL(14,2) NOT NULL,
  grand_total DECIMAL(14,2) NOT NULL,
  amount_paid DECIMAL(14,2) NOT NULL,
  change_given DECIMAL(14,2) NOT NULL DEFAULT 0,
  loyalty_points_earned INT NOT NULL DEFAULT 0,
  loyalty_points_redeemed INT NOT NULL DEFAULT 0,
  void_reason VARCHAR(300),
  version BIGINT NOT NULL DEFAULT 0,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  INDEX idx_sale_date (created_at),
  INDEX idx_sale_cashier (cashier_id, created_at),
  INDEX idx_sale_customer (customer_id),
  INDEX idx_sale_status (status),
  CONSTRAINT fk_sale_branch FOREIGN KEY (branch_id) REFERENCES branches(id),
  CONSTRAINT fk_sale_cust FOREIGN KEY (customer_id) REFERENCES customers(id),
  CONSTRAINT fk_sale_cashier FOREIGN KEY (cashier_id) REFERENCES users(id),
  CONSTRAINT fk_sale_coupon FOREIGN KEY (coupon_id) REFERENCES coupons(id)
) ENGINE=InnoDB;
-- Completed sales are never deleted (no ON DELETE CASCADE from parents; no delete API).

CREATE TABLE sale_items (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  sale_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  product_name VARCHAR(200) NOT NULL,              -- snapshots so invoices survive later product edits
  sku VARCHAR(60) NOT NULL,
  quantity INT NOT NULL,
  returned_quantity INT NOT NULL DEFAULT 0,
  unit_price DECIMAL(12,2) NOT NULL,
  unit_cost DECIMAL(12,2) NOT NULL,                -- cost at time of sale, for profit reports
  discount_amount DECIMAL(12,2) NOT NULL DEFAULT 0,
  tax_percent DECIMAL(5,2) NOT NULL,
  tax_amount DECIMAL(12,2) NOT NULL,
  line_total DECIMAL(14,2) NOT NULL,
  CONSTRAINT chk_si_qty CHECK (quantity > 0),
  CONSTRAINT chk_si_ret CHECK (returned_quantity >= 0 AND returned_quantity <= quantity),
  INDEX idx_si_sale (sale_id),
  INDEX idx_si_product (product_id),
  CONSTRAINT fk_si_sale FOREIGN KEY (sale_id) REFERENCES sales(id),
  CONSTRAINT fk_si_prod FOREIGN KEY (product_id) REFERENCES products(id)
) ENGINE=InnoDB;

-- ===================== PAYMENTS =====================
CREATE TABLE payments (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  sale_id BIGINT NOT NULL,
  method VARCHAR(20) NOT NULL,                     -- CASH, CARD, UPI, BANK_TRANSFER
  amount DECIMAL(14,2) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'RECORDED',  -- RECORDED, REFUNDED, PARTIALLY_REFUNDED
  reference_no VARCHAR(80),                        -- entered by cashier
  verification VARCHAR(20) NOT NULL DEFAULT 'MANUAL_UNVERIFIED', -- no payment gateway integrated: nothing is gateway-verified
  received_by BIGINT NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT chk_pay_amt CHECK (amount > 0),
  INDEX idx_pay_sale (sale_id),
  INDEX idx_pay_method (method, created_at),
  CONSTRAINT fk_pay_sale FOREIGN KEY (sale_id) REFERENCES sales(id),
  CONSTRAINT fk_pay_user FOREIGN KEY (received_by) REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE payment_allocations (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  payment_id BIGINT NOT NULL,
  sale_id BIGINT,
  purchase_id BIGINT,                              -- also used for supplier payments
  allocated_amount DECIMAL(14,2) NOT NULL,
  CONSTRAINT chk_pa_amt CHECK (allocated_amount > 0),
  CONSTRAINT chk_pa_target CHECK ((sale_id IS NOT NULL) <> (purchase_id IS NOT NULL)),
  CONSTRAINT fk_pa_pay FOREIGN KEY (payment_id) REFERENCES payments(id),
  CONSTRAINT fk_pa_sale FOREIGN KEY (sale_id) REFERENCES sales(id),
  CONSTRAINT fk_pa_pur FOREIGN KEY (purchase_id) REFERENCES purchases(id)
) ENGINE=InnoDB;

-- ===================== RETURNS / REFUNDS =====================
-- "Return" is a reserved word in MySQL, so tables are named sale_returns / return_items.
CREATE TABLE sale_returns (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  return_no VARCHAR(30) NOT NULL UNIQUE,
  sale_id BIGINT NOT NULL,
  processed_by BIGINT NOT NULL,
  reason VARCHAR(300) NOT NULL,
  total_refund DECIMAL(14,2) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  INDEX idx_ret_sale (sale_id),
  CONSTRAINT fk_ret_sale FOREIGN KEY (sale_id) REFERENCES sales(id),
  CONSTRAINT fk_ret_user FOREIGN KEY (processed_by) REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE return_items (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  return_id BIGINT NOT NULL,
  sale_item_id BIGINT NOT NULL,
  quantity INT NOT NULL,
  refund_amount DECIMAL(14,2) NOT NULL,
  resellable BOOLEAN NOT NULL,                     -- only TRUE restocks sellable inventory
  CONSTRAINT chk_ri_qty CHECK (quantity > 0),
  CONSTRAINT fk_ri_ret FOREIGN KEY (return_id) REFERENCES sale_returns(id),
  CONSTRAINT fk_ri_si FOREIGN KEY (sale_item_id) REFERENCES sale_items(id)
) ENGINE=InnoDB;

CREATE TABLE refunds (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  return_id BIGINT NOT NULL,
  payment_id BIGINT,
  method VARCHAR(20) NOT NULL,
  amount DECIMAL(14,2) NOT NULL,
  reference_no VARCHAR(80),
  refunded_by BIGINT NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT chk_ref_amt CHECK (amount > 0),
  CONSTRAINT fk_ref_ret FOREIGN KEY (return_id) REFERENCES sale_returns(id),
  CONSTRAINT fk_ref_pay FOREIGN KEY (payment_id) REFERENCES payments(id),
  CONSTRAINT fk_ref_user FOREIGN KEY (refunded_by) REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE coupon_usages (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  coupon_id BIGINT NOT NULL,
  sale_id BIGINT NOT NULL UNIQUE,
  customer_id BIGINT,
  discount_applied DECIMAL(12,2) NOT NULL,
  used_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_cu_coupon FOREIGN KEY (coupon_id) REFERENCES coupons(id),
  CONSTRAINT fk_cu_sale FOREIGN KEY (sale_id) REFERENCES sales(id),
  CONSTRAINT fk_cu_cust FOREIGN KEY (customer_id) REFERENCES customers(id)
) ENGINE=InnoDB;

-- ===================== NOTIFICATIONS / AUDIT / SETTINGS =====================
CREATE TABLE notifications (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  type VARCHAR(30) NOT NULL,                       -- LOW_STOCK, OUT_OF_STOCK, EXPIRING, PURCHASE_CREATED, PURCHASE_RECEIVED, SALE, RETURN, SYSTEM
  title VARCHAR(150) NOT NULL,
  message VARCHAR(500) NOT NULL,
  target_role VARCHAR(120),                        -- comma-separated role names; NULL = all roles
  dedupe_key VARCHAR(120),                         -- e.g. LOW_STOCK:product:42
  resolved BOOLEAN NOT NULL DEFAULT FALSE,         -- unresolved + same dedupe_key => no duplicate is created
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  INDEX idx_notif_role (target_role, created_at),
  INDEX idx_notif_dedupe (dedupe_key, resolved)
) ENGINE=InnoDB;

CREATE TABLE notification_reads (                  -- per-user read state (notifications are shared by role)
  notification_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  read_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (notification_id, user_id),
  CONSTRAINT fk_nr_n FOREIGN KEY (notification_id) REFERENCES notifications(id) ON DELETE CASCADE,
  CONSTRAINT fk_nr_u FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE audit_logs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT,
  username VARCHAR(50),
  action VARCHAR(50) NOT NULL,
  entity_type VARCHAR(40) NOT NULL,
  entity_id VARCHAR(40),
  summary VARCHAR(1000),
  ip_address VARCHAR(45),
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  INDEX idx_audit_entity (entity_type, entity_id),
  INDEX idx_audit_user (user_id, created_at),
  INDEX idx_audit_date (created_at)
) ENGINE=InnoDB;
-- Append-only: the application exposes only INSERT and SELECT for this table.
-- Optionally enforce at DB level:  REVOKE UPDATE, DELETE ON retail_db.audit_logs FROM 'retail_user'@'%';

CREATE TABLE system_settings (
  setting_key VARCHAR(60) PRIMARY KEY,
  setting_value VARCHAR(500),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB;

-- ===================== REFERENCE DATA (no credentials) =====================
INSERT INTO roles (name, description) VALUES
 ('SUPER_ADMIN','Full system access'),
 ('ADMIN','Manages catalog, staff, partners, inventory, purchases, sales'),
 ('MANAGER','Monitors operations, approves purchases, manages returns'),
 ('CASHIER','POS and billing'),
 ('INVENTORY_STAFF','Stock management');

INSERT INTO branches (code, name, address) VALUES ('MAIN', 'Main Store', 'Update in Settings');

INSERT INTO system_settings (setting_key, setting_value) VALUES
 ('loyalty.points_per_100_spent','1'),
 ('loyalty.point_value','1.00'),
 ('cashier.max_discount_percent','10'),
 ('expiry.alert_days','30');
