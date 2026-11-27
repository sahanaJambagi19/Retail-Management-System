# Retail Management System

Spring Boot 3 (Java 17) + MySQL 8 backend with a Bootstrap 5 / vanilla-JS frontend served by the same app on **http://localhost:8080**.

> **Status honesty:** the code has **not been compiled or run** in the environment where it was written (no Maven Central access). It *has* been
> statically cross-checked: javac syntax pass (no syntax errors), every repository method called by services exists, entity columns match `db/schema.sql`,
> `db/seed-demo.sql` columns match the schema, and JS passes `node --check`. Expect at most a few small compile errors on your first `mvn clean install`.
> A GitHub Actions workflow (`.github/workflows/ci.yml`) compiles and runs all tests (including Testcontainers) on every push, so push the project to GitHub for a real verdict.

## Quick start (Windows, no Docker)
1. Install JDK 17+ (21 works), Maven 3.9+ and MySQL 8.
2. Copy `.env.example` to `.env` and edit it (DB password, `JWT_SECRET` of 32+ characters, bootstrap admin email/password). The app reads `.env` automatically.
3. `setup-db.bat <mysql-root-password> <same-password-as-DB_PASSWORD>` — creates the database, user and tables.
4. `run.bat` (Linux/macOS: `./run.sh`) → open http://localhost:8080 and log in as `superadmin` with your bootstrap password.
5. Optional demo data: `mysql -u root -p retail_db < db\seed-demo.sql`

## 1. Prerequisites
* JDK 17+ (`java -version`) and Maven 3.9+ (`mvn -v`)
* MySQL 8 (local install **or** Docker) and optionally MySQL Workbench
* Internet access in the browser: Bootstrap, Bootstrap Icons and Chart.js load from the jsDelivr CDN (self-host them for offline use / add SRI hashes for production)
* Docker is only needed for the Testcontainers tests

## 2. Database
**Option A – Docker** (MySQL only; `docker compose --profile app up -d --build` also runs the app itself on :8080 using the root `Dockerfile`)
```bash
export MYSQL_ROOT_PASSWORD='root-pass-1' DB_PASSWORD='retail-db-pass-1'
docker compose up -d            # creates retail_db + retail_user and loads db/schema.sql
```
**Option B – local MySQL**
```bash
mysql -u root -p < db/schema.sql
mysql -u root -p -e "CREATE USER 'retail_user'@'localhost' IDENTIFIED BY 'retail-db-pass-1'; GRANT ALL ON retail_db.* TO 'retail_user'@'localhost';"
```
Optional audit hardening: `REVOKE UPDATE, DELETE ON retail_db.audit_logs FROM 'retail_user'@'localhost';`

## 3. Configuration (environment variables – nothing secret lives in the repo)
| Variable | Required | Meaning |
|---|---|---|
| `DB_PASSWORD` | yes | password of `retail_user` |
| `DB_URL`, `DB_USERNAME` | no | default `jdbc:mysql://localhost:3306/retail_db…`, `retail_user` |
| `JWT_SECRET` | yes | ≥ 32 chars: `openssl rand -base64 48` |
| `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_PASSWORD` | first start | creates the first SUPER_ADMIN **only if the users table is empty** (password: 8+ chars, letter + digit). `BOOTSTRAP_ADMIN_USERNAME` defaults to `superadmin` |
| `COOKIE_SECURE` | prod | `true` when served over HTTPS |
| `CORS_ORIGINS` | no | default `http://localhost:8080` |
| `EXPOSE_ACCESS_TOKEN` | dev | `true` returns the access token in the login body for Swagger/Postman |
| `STORE_NAME`, `STORE_ADDRESS`, `STORE_GSTIN`, `UPLOAD_DIR`, `MAIL_*` | no | see `application.properties` |

Linux/macOS:
```bash
export DB_PASSWORD='retail-db-pass-1'
export JWT_SECRET="$(openssl rand -base64 48)"
export BOOTSTRAP_ADMIN_EMAIL='admin@yourstore.com'
export BOOTSTRAP_ADMIN_PASSWORD='ChooseAStrongOne1'
```
Windows PowerShell: `$env:DB_PASSWORD='...'; $env:JWT_SECRET='...'; $env:BOOTSTRAP_ADMIN_EMAIL='...'; $env:BOOTSTRAP_ADMIN_PASSWORD='...'`

## 4. Build and run
```bash
mvn clean install              # runs unit tests; integration tests need Docker and are skipped automatically without it
# no Docker?  mvn clean install -DskipTests
mvn spring-boot:run
```
Open **http://localhost:8080** → log in with the bootstrap admin (`superadmin` / the password you exported).
Swagger UI: **http://localhost:8080/swagger-ui.html** (start with `EXPOSE_ACCESS_TOKEN=true`, call `POST /api/auth/login`, copy `accessToken`, click *Authorize*).

Optional demo data (after the first start): `mysql -u root -p retail_db < db/seed-demo.sql`
Then: Employees → add a CASHIER, a MANAGER and an INVENTORY_STAFF user and log in as each to see role-based menus.

## 5. Tests
`mvn test` – unit tests (Money, CouponService, StockService) always run. `RetailFlowIntegrationTest` (checkout atomicity, stock, purchases, returns, coupons)
and `SecurityIntegrationTest` (401/403, HttpOnly cookies, CSRF, refresh rotation) start a MySQL 8 Testcontainer.

## 6. Architecture
`controller → service → repository → MySQL`; DTO records for every request/response; one `GlobalExceptionHandler`; JWT in HttpOnly cookies.
```
src/main/java/com/retailmanagement/{config,controller,dto,entity,enums,exception,repository,security,service,util}
src/main/resources/static/{*.html, css/app.css, js/{api,ui,layout}.js}
db/{schema.sql, seed-demo.sql}  docs/postman collection  Dockerfile  run.bat/run.sh  setup-db.bat
```
Frontend pages (24): login, dashboard, products, product-form, categories, inventory, stock-movements, suppliers, customers, purchases, purchase-details, pos, sales, sale-details, invoice, payments, returns, coupons, employees, reports, notifications, profile, settings, audit-logs. Forgot/reset password are part of login.html (`?reset=<token>`).

## 7. Key design decisions and assumptions
* **Auth**: access JWT (15 min) + refresh token (7 days) in HttpOnly cookies; refresh tokens are stored as SHA-256 hashes, rotated on every use, and re-use revokes the whole token family. CSRF protection is on (cookie + `X-XSRF-TOKEN` header, handled in `api.js`). Account locks for 15 min after 5 bad passwords. Role changes/disable take effect when the 15-min access token expires (disable also revokes refresh tokens).
* **No public self-registration** (security): accounts are created by SUPER_ADMIN/ADMIN in *Employees*. ADMIN can only create MANAGER/CASHIER/INVENTORY_STAFF.
* **Forgot password**: the reset link is emailed when `MAIL_ENABLED=true`; otherwise it is written to the server log (development convenience only).
* **Stock**: single source of truth is `inventory` (per branch, `CHECK quantity >= 0`). All changes go through `StockService`, which takes a pessimistic row lock and always writes a `stock_movements` row. Locks are taken in a fixed order to avoid deadlocks.
* **Checkout** is one transaction: price calculation, stock locks, gap-free invoice number, sale/items/payments, stock reduction + movements, coupon usage, loyalty points. Prices/discounts/tax are always computed server-side (the POS calls `/api/pos/quote` for the exact numbers it shows).
* **Money**: `BigDecimal`, 2 dp, HALF_UP; tax is exclusive (added on top of the discounted price). Order-level discounts are applied in this order: customer discount → manual % → coupon → loyalty points, then spread proportionally over lines.
* **Payments**: CASH/CARD/UPI/BANK_TRANSFER, at most one entry per method per sale; non-cash needs a reference number; cash is stored net of change. **No payment gateway is integrated**, so non-cash payments are `MANUAL_UNVERIFIED` until a manager confirms them – the UI and API say so explicitly. Because sales are always paid in full at checkout, there is no separate `POST /api/payments`; payments are created only by checkout.
* **Returns**: limited to purchased − already returned; refunds add up exactly to the line total; only items flagged resellable are restocked; voiding is only for untouched COMPLETED sales. Completed sales are never deleted.
* **Profit** = net revenue (ex-tax, after discounts and returns) − cost of goods (unit cost captured at sale time). Returned units are treated as cost-reversed, including damaged ones (simplification).
* **Supplier payments** are tracked as `purchases.amount_paid` (the `payments` table is sale-specific).
* **Notifications** are shared by role with per-user read state; low/out-of-stock alerts are de-duplicated until the condition clears.
* **Audit log** is append-only (`@Immutable` entity, no update/delete endpoints).
* Single `branch` per user; inventory pages operate on the user's branch (SUPER_ADMIN → first active branch). Transfers between branches are supported.
* Product images and the store logo are stored under `UPLOAD_DIR` (default `./uploads`), type-checked by magic bytes, max 2 MB.

## 8. Known gaps / not done
* Not compiled or executed here (see top). Concurrency behaviour (locks, deadlock ordering) is designed but untested under real load.
* `docs/retail-management.postman_collection.json` lists every endpoint with a login script, but request bodies are empty placeholders; Swagger UI shows each schema.
* Customer-specific discounts are a per-customer percentage; "customer-specific offers" are coupons restricted to one customer.
* Frontend uses CDN assets without SRI; no i18n; currency is set in `static/js/api.js` (`CONFIG`).
* No gateway-verified payments, no barcode generation/printing, no multi-currency.
