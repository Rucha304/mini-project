# BuildSync – Master Task List & Implementation Roadmap

> **Repository:** `Rucha304/mini-project` (branch `main`)
> **Companion Document:** See `PROJECT_STATUS.md` for verified module status and architecture details.
> **Priority Legend:**
> - **P0 (Critical):** Security gaps, broken core flows, or data-integrity / crash bugs.
> - **P1 (High):** Core ERP modules promised in navigation/README or major incomplete CRUD workflows.
> - **P2 (Medium):** Secondary ERP modules, workflow enhancements, and UX/consistency fixes.
> - **P3 (Low):** Operational polish, performance, testing, and quality-of-life improvements.

---

## 1. Bugs to Fix (Existing Code)

### P0 – Critical Bugs & Security Fixes
- [x] **Implement `LogoutServlet` (`GET`/`POST /logout`)** *(Completed — `com.buildsync.controller.LogoutServlet`)*
  - Uses `request.getSession(false)`, invalidates existing sessions, clears `JSESSIONID` cookie (`Path=<contextPath>`, `HttpOnly`, `Max-Age=0`, `Secure` on HTTPS), sets no-cache headers, and redirects to `/index.html`.
- [x] **Protect HTML Pages with `AuthFilter` (`javax.servlet.Filter`)** *(Completed — `com.buildsync.filter.AuthFilter`)*
  - Protects `dashboard.html`, `projects.html`, `estimates.html`, and `invoices.html` (`302 -> /index.html`), and `/projects-data`, `/clients-data`, `/boq-data`, `/invoices-data` (`401 JSON`), using `getSession(false)` + `userId` while allowing public login/static assets.
- [x] **Fix `InvoiceServlet.doPut` `NullPointerException` on null/missing `dueDate`** *(Completed — `InvoiceServlet.java:320-322`)*
  - Safely checks `data.has("dueDate") && !data.get("dueDate").isJsonNull()` and trims before validating/storing `NULL` or `java.sql.Date`, preserving Overdue validation.
- [x] **Fix `BOQServlet` Re-Save Crash & Add `PUT` Update Support** *(Completed — `BOQServlet.java`, `estimates.html`)*
  - Implemented `PUT /boq-data` updating `estimates` + replacing `boq_items` transactionally by `estimate_id` while keeping `estimate_no` unique and unchanged, returning `409 Conflict` on duplicate `estimate_no` and `400`/`404` for invalid/nonexistent IDs or payloads; wired `currentEstimateId` tracking in `estimates.html` (`POST` create -> `PUT` re-save).
- [x] **Remove Raw Session ID Debug Logging** *(Completed — `LoginServlet.java`, `ProjectServlet.java`)*
  - Removed `LOGIN SESSION ID` / `LOGIN USER ID` and `PROJECT REQUEST SESSION` / `PROJECT REQUEST USER` stdout debug prints while preserving error logging.

### P1 – High-Priority Bugs
- [x] **Display Login Error Message on `?error=invalid`** *(Completed — `index.html`, `js/script.js`)*
  - Parses `?error=invalid` in `js/script.js` and renders a clear styled alert inside `#formMessage` with `role="alert"`.
- [x] **Fix Unclosed `<nav class="sidebar">` & Dead Sidebar Links in `estimates.html`** *(Completed — `estimates.html`)*
  - Unified `estimates.html` into the shared `css/dashboard.css` ERP shell with all 9 sidebar module links.
- [x] **Fix Unclosed `<div class="form-grid">` and Duplicate Empty Panel in `invoices.html`** *(Completed — `invoices.html`)*
  - Closed `.form-grid` before `.form-actions`, removed stray empty `#allInvoicesPanel`, fixed error row `colspan="9"` -> `colspan="10"`, and removed dead unused `const invoice`.
- [x] **Fix "Create Invoice" Button Not Resetting Edit Mode** *(Completed — `invoices.html`)*
  - Added `resetInvoiceForm()` wired to `#newInvoiceBtn` and `#cancelInvoiceBtn` so Edit state (`currentEditingInvoiceId`), heading, date, and defaults always reset cleanly.
- [x] **Return `409 Conflict` for Duplicate `invoice_number`** *(Completed — `InvoiceServlet.java`)*
  - Added project existence validation (`400`), `SQLIntegrityConstraintViolationException` -> `409 Conflict` in both `doPost()` and `doPut()`, and a payment-ledger consistency check (`409`) preventing `paid_amount` from being set below recorded payments.
- [x] **Reset BOQ Form When Switching to a Project Without Saved Estimates** *(Completed — `estimates.html`)*
  - Clears `items`, `currentEstimateId`, and form fields, re-renders the empty BOQ table, and shows a non-blocking info banner.
- [x] **Fix Project Error Responses, Status Mismatches & Outdated Error Messages** *(Completed — `projects.html`, `js/projects.js`, `ProjectServlet.java`)*
  - Aligned all 6 DB ENUM statuses, standardized JSON error responses across `ProjectServlet`, added `401` login redirects, and replaced placeholder alert/table messages with real server feedback.

### P2 – Medium-Priority Bugs
- [ ] **Add Date Order Validation Across Remaining Modules**
  - *(Completed for `ProjectServlet`: rejects `expectedEndDate < startDate` and `actualEndDate < startDate`.)*
  - Remaining: reject `validUntil < estimateDate` in `BOQServlet`, and `dueDate < invoiceDate` in `InvoiceServlet`.
- [x] **Fix `BOQServlet.doGet` Error Code on Invalid `estimateId`** *(Completed — `BOQServlet.java`)*
  - Returns `400 Bad Request` on non-integer or `<= 0` `estimateId`.
- [ ] **Set Explicit `BigDecimal` Scale & `RoundingMode.HALF_UP` in `BOQServlet`** (`BOQServlet.java:281-292`)
  - Match `DECIMAL(15,2)` database columns cleanly during contingency and GST calculations.
- [ ] **Fix `estimates.html` `preparedBy` Field Mismatch** (`estimates.html:330-332`, `BOQServlet.java:314`)
  - Either display the logged-in user's name (read-only) and return `preparedByName` in `GET /boq-data?estimateId=X`, instead of accepting an ignored text field.

---

## 2. Remaining Tasks on Partially Built Modules

### P1 – High Priority
- [x] **Dashboard Backend (`DashboardServlet` -> `GET /dashboard-data`)** *(Completed — `DashboardServlet.java`, `dashboard.html`, `js/dashboard.js`)*
  - Implemented SQL-exact KPI aggregations (projects, clients, estimates, invoices, invoiced amount, payments received, outstanding, overdue), real Chart.js financial (`Last 6 Months` / `This Month`) & 6-status distribution charts, recent projects, upcoming active deadlines, recent invoices, and session user info.
- [x] **Complete Project Management CRUD (`projects.html`, `js/projects.js`, `ProjectServlet.java`)** *(Completed)*
  - Implemented `GET` (all + `?id=`), `POST`, `PUT` (full edit + quick status update), `DELETE` (with `409` dependency checks for `estimates`/`invoices`/`designs`), `GET /project-managers` for manager assignment, `actual_end_date`, real KPI summary cards, and Project Details modal.
- [x] **Build Dedicated Client Management Module (`clients.html`, `js/clients.js`, `ClientServlet.java`)** *(Completed)*
  - Created dedicated `clients.html` protected by `AuthFilter`, implemented `ClientServlet` (`GET` all + `?id=` with linked projects, `POST`, `PUT`, `DELETE` with `409` linked-project guard), email/phone validation, real KPI summary cards, search, and Details modal.
- [ ] **Complete Estimation & BOQ Module (`estimates.html`, `BOQServlet.java`)**
  - Add list/selector of all estimates for a selected project (not only the latest one).
  - Add `DELETE /boq-data?estimateId=...` (checking `invoices.estimate_id` references first).
  - Implement **Labour & Overheads**, **Equipment Cost**, and **Other Expenses** tabs and persist `labour_cost`, `equipment_cost`, `other_cost` instead of hardcoding `0`.
  - Implement Estimate status workflow (`Draft` -> `Submitted` -> `Approved` / `Rejected`).
- [ ] **Enhance Billing & Invoices (`invoices.html`, `InvoiceServlet.java`)**
  - Allow linking an invoice to an approved estimate (`invoices.estimate_id`, currently hardcoded `NULL`).
  - Add status filter dropdown and printable/PDF invoice view.
  - *(Completed: transactional `invoices.paid_amount` reconciliation against `SUM(payments.amount)` enforced in `InvoiceServlet` and `PaymentServlet`.)*

---

## 3. Missing ERP Modules & Features

### P1 – High Priority
- [x] **Payment Management Module (`payments.html`, `js/payments.js`, `PaymentServlet.java` -> `/payments-data`)** *(Completed)*
  - Records partial and full payments transactionally with row-level locking on `invoices`, updates `invoices.paid_amount` and `invoices.status` (`Partially Paid` / `Paid`), prevents overpayment (`400`) and duplicate transaction references (`409`), and supports details, filtering, and transactional reversals (`DELETE`).
- [x] **User Management & Account Settings (`users.html`, `js/users.js`, `settings.html`, `UserServlet.java` -> `/users-data`)** *(Completed)*
  - Implemented protected user directory & self-service settings: list/create/edit/activate/deactivate/delete users, BCrypt password hashing (`gensalt(12)`), role assignment across all 6 DB ENUM roles, search & filters, zero password-hash exposure, safety guards blocking self-deactivation/self-deletion (`400`), last active Admin removal/demotion (`409`), and FK-referenced deletion (`409`).
- [ ] **Role-Based Access Control (RBAC) Enforcement** *(Optional post-presentation enhancement)*
  - Enforce per-role permissions in backend servlets/filters based on `session.getAttribute("role")` once a role permission matrix is approved.

### P2 – Medium Priority
- [x] **Reports & Analytics Module (`reports.html`, `js/reports.js`, `ReportServlet.java` -> `/reports-data`)** *(Completed)*
  - Implemented all 6 real-time SQL reports (`project-summary`, `project-status`, `client-projects`, `invoices`, `payments`, `outstanding`) with date/status/method/search filters, summary totals, print view, and server-side CSV export (`format=csv`).
- [x] **Design & Drawing Management Module (`designs.html`, `js/designs.js`, `DesignServlet.java` -> `/designs-data`)** *(Completed)*
  - Implemented protected Design Management CRUD + View Details modal linked to existing `projects` & `clients`, version & file-path tracking, submitter/reviewer assignment, all 6 DB ENUM review statuses, live KPIs, and search/project/status filters. *(Binary multipart file upload remains an optional future enhancement.)*
- [ ] **Activity / Audit Logging**
  - Add an `activity_logs` table (via a separate migration SQL script) and record key create/update/delete/approval actions to power Dashboard "Recent Activity" and audit trails.
- [ ] **Login Quality-of-Life Features**
  - Either implement or remove dead UI controls (`#rememberMe`, `#forgotPassword`) on `index.html`.
  - Handle expired sessions gracefully across all pages (redirect to `index.html?error=session_expired` on `401`).

---

## 4. Technical & Architectural Improvements

### P2 – Medium Priority
- [x] **Standardize Frontend Layout & Navigation Across All Pages** *(Completed)*
  - All 10 protected pages (`dashboard.html`, `projects.html`, `clients.html`, `designs.html`, `estimates.html`, `invoices.html`, `payments.html`, `reports.html`, `users.html`, `settings.html`) now share `css/dashboard.css` and unified 9-module sidebar + profile/settings/logout navigation with zero `404` links. *(Extracting inline JS from `estimates.html` and `invoices.html` into external files remains an optional cleanup.)*
- [ ] **Add Service / DAO Layer & Shared Response Utility**
  - Separate SQL/JDBC logic (`dao/`) and validation (`service/`) from HTTP servlets (`controller/`).
  - Standardize all API error responses as JSON (`{ "error": "...", "message": "..." }`) across every servlet.
- [ ] **Add Database Connection Pooling & Clean Driver Deregistration**
  - Replace per-request `DriverManager.getConnection()` with HikariCP or Tomcat JNDI `DataSource`, and add a `ServletContextListener` to cleanly close the pool / deregister JDBC drivers on Tomcat stop/undeploy.
- [ ] **Add `WEB-INF/web.xml` (or Servlet Configuration)**
  - Configure welcome file (`index.html`), session timeout & `HttpOnly`/`SameSite` cookie flags, and custom 404/500 error pages.

### P3 – Low Priority
- [ ] **Add Security Hardening**
  - Add CSRF token validation on state-changing requests (`POST`/`PUT`/`DELETE`), login rate-limiting/lockout, and HTTP security headers (`X-Content-Type-Options`, `X-Frame-Options`, `Content-Security-Policy`).
- [ ] **Establish Automated Testing**
  - Add JUnit 5 tests in `src/test/java/` covering `DBConnection` configuration precedence, BCrypt authentication, BOQ BigDecimal calculations, invoice payment/status validation rules, and servlet integration tests.
  - Move manual CLI tools (`TestConnection.java`, `GeneratePasswordHash.java`) out of the production WAR or into a separate helper profile/source set.
- [ ] **Database Schema Migration Discipline**
  - Keep `buildsync_db.sql` as baseline and place future schema changes (e.g., `activity_logs`, `projects.progress`, `projects.project_code`) in numbered scripts under `database/migrations/` so teammates can upgrade local databases safely without losing data.
- [ ] **Reduce External CDN Dependency**
  - Consider bundling Bootstrap, Bootstrap Icons, and Chart.js locally in `webapp/vendor/` if offline/intranet deployment is required.

---

## 5. Suggested Implementation Order

Work through these phases sequentially to stabilize security and existing features before expanding into new modules:

| Phase | Goal | Key Deliverables |
| --- | --- | --- |
| **Phase 1: Security & Broken Core Flows** *(P0)* | Make the existing app safe and stop 404/500 crashes | `LogoutServlet`, `AuthFilter`, remove session debug prints, display `?error=invalid`, fix `InvoiceServlet.doPut` NPE, fix `BOQServlet` `PUT` update & duplicate key `409`, fix unclosed HTML tags in `estimates.html` & `invoices.html`. |
| **Phase 2: Finish Partially Built Modules** *(P1)* | Bring existing modules to true 100% completion | `DashboardServlet` (`/dashboard-data` + live charts), `projects.html` + `ProjectServlet` Edit/Delete/Details & status fixes, dedicated `clients.html` + full Client CRUD, `estimates.html` multi-estimate selector + Labour/Expenses tabs + status workflow, `invoices.html` estimate linkage & form reset fix. |
| **Phase 3: Core Missing ERP Modules** *(P1)* | Eliminate remaining sidebar 404s and complete financial loop | `payments.html` + `PaymentServlet` (with transactional `invoices.paid_amount` / status sync), `users.html`/`settings.html` + `UserServlet` + role-based access control (RBAC) across all servlets. |
| **Phase 4: Reports, Designs & Audit Trail** *(P2)* | Complete remaining ERP modules | `reports.html` + `ReportServlet` (financial & aging reports + CSV), `designs.html` + `DesignServlet` (secure file upload & review workflow), `activity_logs` migration & feed. |
| **Phase 5: Architecture, Pooling & Testing** *(P2–P3)* | Production readiness & maintainability | Extract inline JS & unify UI layout, DAO/Service refactor, connection pool + context cleanup listener, JUnit 5 test suite, CSRF & security headers. |
