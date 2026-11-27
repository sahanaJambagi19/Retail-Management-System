-- OPTIONAL demo data. Run AFTER the application has started once (so the SUPER_ADMIN exists):
--   mysql -u root -p retail_db < db/seed-demo.sql
USE retail_db;
SET @b = (SELECT id FROM branches ORDER BY id LIMIT 1);
SET @u = (SELECT id FROM users ORDER BY id LIMIT 1);   -- NULL here means the app has not created the SUPER_ADMIN yet: start the app first.

INSERT INTO categories (name, description) VALUES
 ('Groceries', 'Staples and packaged food'), ('Beverages', 'Drinks and juices'), ('Personal care', 'Soaps, shampoos and hygiene'), ('Household', 'Cleaning and home essentials'), ('Dairy', 'Milk, curd and cheese');
INSERT INTO brands (name) VALUES ('FreshFarm'), ('PureSip'), ('GlowCare'), ('HomeEase');

INSERT INTO products (name, sku, barcode, description, category_id, brand_id, purchase_price, selling_price, tax_percent, min_stock, unit, perishable, expiry_date, status) VALUES
 ('Basmati Rice 5kg', 'GRO-RICE-5', '8901000000011', 'Long grain basmati', (SELECT id FROM categories WHERE name='Groceries'), (SELECT id FROM brands WHERE name='FreshFarm'), 410.00, 520.00, 5.00, 10, 'PCS', 0, NULL, 'ACTIVE'),
 ('Sunflower Oil 1L', 'GRO-OIL-1', '8901000000028', 'Refined sunflower oil', (SELECT id FROM categories WHERE name='Groceries'), (SELECT id FROM brands WHERE name='FreshFarm'), 118.00, 145.00, 5.00, 15, 'PCS', 0, NULL, 'ACTIVE'),
 ('Toor Dal 1kg', 'GRO-DAL-1', '8901000000035', 'Split pigeon peas', (SELECT id FROM categories WHERE name='Groceries'), (SELECT id FROM brands WHERE name='FreshFarm'), 135.00, 168.00, 5.00, 10, 'PCS', 0, NULL, 'ACTIVE'),
 ('Sugar 1kg', 'GRO-SUG-1', '8901000000042', 'Refined sugar', (SELECT id FROM categories WHERE name='Groceries'), NULL, 38.00, 48.00, 5.00, 20, 'PCS', 0, NULL, 'ACTIVE'),
 ('Orange Juice 1L', 'BEV-OJ-1', '8901000000059', '100% orange juice', (SELECT id FROM categories WHERE name='Beverages'), (SELECT id FROM brands WHERE name='PureSip'), 70.00, 99.00, 12.00, 12, 'PCS', 1, DATE_ADD(CURDATE(), INTERVAL 120 DAY), 'ACTIVE'),
 ('Mineral Water 1L', 'BEV-WAT-1', '8901000000066', 'Packaged drinking water', (SELECT id FROM categories WHERE name='Beverages'), (SELECT id FROM brands WHERE name='PureSip'), 12.00, 20.00, 18.00, 48, 'PCS', 0, NULL, 'ACTIVE'),
 ('Cola 750ml', 'BEV-COL-75', '8901000000073', 'Carbonated soft drink', (SELECT id FROM categories WHERE name='Beverages'), NULL, 32.00, 45.00, 28.00, 24, 'PCS', 0, NULL, 'ACTIVE'),
 ('Herbal Soap 100g', 'PC-SOAP-100', '8901000000080', 'Herbal bathing soap', (SELECT id FROM categories WHERE name='Personal care'), (SELECT id FROM brands WHERE name='GlowCare'), 24.00, 38.00, 18.00, 20, 'PCS', 0, NULL, 'ACTIVE'),
 ('Shampoo 340ml', 'PC-SHA-340', '8901000000097', 'Anti-dandruff shampoo', (SELECT id FROM categories WHERE name='Personal care'), (SELECT id FROM brands WHERE name='GlowCare'), 165.00, 225.00, 18.00, 8, 'PCS', 0, NULL, 'ACTIVE'),
 ('Dish Wash Liquid 500ml', 'HH-DISH-500', '8901000000103', 'Lemon dish wash', (SELECT id FROM categories WHERE name='Household'), (SELECT id FROM brands WHERE name='HomeEase'), 68.00, 95.00, 18.00, 10, 'PCS', 0, NULL, 'ACTIVE'),
 ('Floor Cleaner 1L', 'HH-FLR-1', '8901000000110', 'Disinfectant floor cleaner', (SELECT id FROM categories WHERE name='Household'), (SELECT id FROM brands WHERE name='HomeEase'), 92.00, 130.00, 18.00, 10, 'PCS', 0, NULL, 'ACTIVE'),
 ('Full Cream Milk 1L', 'DAI-MLK-1', '8901000000127', 'Pasteurised milk', (SELECT id FROM categories WHERE name='Dairy'), (SELECT id FROM brands WHERE name='FreshFarm'), 52.00, 66.00, 0.00, 20, 'PCS', 1, DATE_ADD(CURDATE(), INTERVAL 20 DAY), 'ACTIVE');

-- stock: 40 of everything, then a few deliberately low / out so alerts can be seen
INSERT INTO inventory (product_id, branch_id, quantity, version) SELECT id, @b, 40, 0 FROM products;
UPDATE inventory SET quantity = 3 WHERE product_id = (SELECT id FROM products WHERE sku = 'GRO-OIL-1') AND branch_id = @b;
UPDATE inventory SET quantity = 0 WHERE product_id = (SELECT id FROM products WHERE sku = 'PC-SHA-340') AND branch_id = @b;
INSERT INTO stock_movements (product_id, branch_id, previous_quantity, changed_quantity, new_quantity, movement_type, reference_type, user_id, remarks)
  SELECT product_id, branch_id, 0, quantity, quantity, 'OPENING', 'SEED', @u, 'Demo opening stock' FROM inventory WHERE quantity > 0 AND branch_id = @b;

INSERT INTO suppliers (company_name, contact_person, email, phone, address, gst_number, status) VALUES
 ('Sunrise Wholesale Traders', 'Ravi Kumar', 'ravi@sunrise.example', '9800000001', '12 Market Road, Bengaluru', '29ABCDE1234F1Z5', 'ACTIVE'),
 ('Metro Beverages Pvt Ltd', 'Anita Rao', 'anita@metrobev.example', '9800000002', '5 Industrial Area, Bengaluru', NULL, 'ACTIVE');

INSERT INTO customers (full_name, email, phone, loyalty_points, discount_percent, active) VALUES
 ('Priya Sharma', 'priya@example.com', '9811111111', 120, 0.00, 1),
 ('Arjun Mehta', 'arjun@example.com', '9822222222', 40, 5.00, 1),
 ('Neha Iyer', NULL, '9833333333', 0, 0.00, 1);

INSERT INTO coupons (code, description, discount_type, discount_value, min_purchase, max_discount, valid_from, valid_until, usage_limit, customer_id, active)
 VALUES ('WELCOME10', '10% off orders above 500 (max 200)', 'PERCENTAGE', 10.00, 500.00, 200.00, NOW(), DATE_ADD(NOW(), INTERVAL 90 DAY), NULL, NULL, 1);
INSERT INTO discounts (name, discount_type, discount_value, category_id, product_id, valid_from, valid_until, active)
 VALUES ('Beverage week', 'PERCENTAGE', 5.00, (SELECT id FROM categories WHERE name='Beverages'), NULL, NOW(), DATE_ADD(NOW(), INTERVAL 30 DAY), 1);

-- product icons
UPDATE products SET image_path='/img/products/GRO-RICE-5.svg' WHERE sku='GRO-RICE-5';
UPDATE products SET image_path='/img/products/GRO-OIL-1.svg' WHERE sku='GRO-OIL-1';
UPDATE products SET image_path='/img/products/GRO-DAL-1.svg' WHERE sku='GRO-DAL-1';
UPDATE products SET image_path='/img/products/GRO-SUG-1.svg' WHERE sku='GRO-SUG-1';
UPDATE products SET image_path='/img/products/BEV-OJ-1.svg' WHERE sku='BEV-OJ-1';
UPDATE products SET image_path='/img/products/BEV-WAT-1.svg' WHERE sku='BEV-WAT-1';
UPDATE products SET image_path='/img/products/BEV-COL-75.svg' WHERE sku='BEV-COL-75';
UPDATE products SET image_path='/img/products/PC-SOAP-100.svg' WHERE sku='PC-SOAP-100';
UPDATE products SET image_path='/img/products/PC-SHA-340.svg' WHERE sku='PC-SHA-340';
UPDATE products SET image_path='/img/products/HH-DISH-500.svg' WHERE sku='HH-DISH-500';
UPDATE products SET image_path='/img/products/HH-FLR-1.svg' WHERE sku='HH-FLR-1';
UPDATE products SET image_path='/img/products/DAI-MLK-1.svg' WHERE sku='DAI-MLK-1';
