-- Gives each demo product its own icon (files live in static/img/products). Safe to run any time:
-- mysql -u root -p retail_db < db/seed-images.sql
USE retail_db;
UPDATE products SET image_path='/img/products/GRO-RICE-5.svg' WHERE sku='GRO-RICE-5' AND image_path IS NULL;
UPDATE products SET image_path='/img/products/GRO-OIL-1.svg' WHERE sku='GRO-OIL-1' AND image_path IS NULL;
UPDATE products SET image_path='/img/products/GRO-DAL-1.svg' WHERE sku='GRO-DAL-1' AND image_path IS NULL;
UPDATE products SET image_path='/img/products/GRO-SUG-1.svg' WHERE sku='GRO-SUG-1' AND image_path IS NULL;
UPDATE products SET image_path='/img/products/BEV-OJ-1.svg' WHERE sku='BEV-OJ-1' AND image_path IS NULL;
UPDATE products SET image_path='/img/products/BEV-WAT-1.svg' WHERE sku='BEV-WAT-1' AND image_path IS NULL;
UPDATE products SET image_path='/img/products/BEV-COL-75.svg' WHERE sku='BEV-COL-75' AND image_path IS NULL;
UPDATE products SET image_path='/img/products/PC-SOAP-100.svg' WHERE sku='PC-SOAP-100' AND image_path IS NULL;
UPDATE products SET image_path='/img/products/PC-SHA-340.svg' WHERE sku='PC-SHA-340' AND image_path IS NULL;
UPDATE products SET image_path='/img/products/HH-DISH-500.svg' WHERE sku='HH-DISH-500' AND image_path IS NULL;
UPDATE products SET image_path='/img/products/HH-FLR-1.svg' WHERE sku='HH-FLR-1' AND image_path IS NULL;
UPDATE products SET image_path='/img/products/DAI-MLK-1.svg' WHERE sku='DAI-MLK-1' AND image_path IS NULL;
