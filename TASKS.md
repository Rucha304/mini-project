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
- [ ] **Fix `BOQServlet` Re-Save Crash & Add `PUT` Update Support** (`BOQServlet.java`, `estimates.html`)
  - Re-saving a loaded estimate currently sends `POST`, hitting `UNIQUE KEY uq_estimates_estimate_no` and failing with `HTTP 500`.
  - Add `PUT /boq-data` to update an existing estimate header and replace its `boq_items` transactionally, and return `409 Conflict` on genuine duplicate `estimate_no`.
- [ ] **Remove Raw Session ID Debug Logging** (`LoginServlet.java:64-65`, `ProjectServlet.java:35-39`)
  - Remove `System.out.println("LOGIN SESSION ID: ...")` and `System.out.println("PROJECT REQUEST SESSION: ...")` to avoid leaking session identifiers in logs.

### P1 – High-Priority Bugs
- [ ] **Display Login Error Message on `?error=invalid`** (`index.html`, `js/script.js`)
  - Read `error` query param in `script.js` and display a clear invalid-credentials message inside existing `#formMessage`.
- [ ] **Fix Unclosed `<nav class="sidebar">` in `estimates.html`** (`estimates.html:292-301`)
  - Close `</nav>` before `<main>`, and replace dead `href="#"` links (`Billing & Invoices` -> `invoices.html`, `Payments` -> `payments.html`).
- [ ] **Fix Unclosed `<div class="form-grid">` and Duplicate Empty Panel in `invoices.html`** (`invoices.html:455-530`)
  - Close `.form-grid` before `.form-actions`, remove stray empty `<div class="invoice-panel" id="allInvoicesPanel"></div>`, fix error row `colspan="9"` -> `colspan="10"` (`invoices.html:698`), and remove dead unused `const invoice` (`invoices.html:888-894`).
- [ ] **Fix "Create Invoice" Button Not Resetting Edit Mode** (`invoices.html:626-632`)
  - Reset `currentEditingInvoiceId = null`, reset the form, and restore heading `"Create New Invoice"` when `#newInvoiceBtn` is clicked.
- [ ] **Return `409 Conflict` for Duplicate `invoice_number`** (`InvoiceServlet.java`)
  - Catch `SQLIntegrityConstraintViolationException` cleanly instead of returning a generic `500` error.
- [ ] **Reset BOQ Form When Switching to a Project Without Saved Estimates** (`estimates.html:649-675`)
  - Clear `items`, reset form fields, and re-render empty table instead of leaving the previous project's BOQ items on screen.
- [ ] **Fix Project Status Mismatches & Outdated Error Messages** (`projects.html`, `ProjectServlet.java`)
  - Allow `Cancelled` in `ProjectServlet.saveProject()` (matching DB ENUM), add `Created` and `Cancelled` to `statusFilter`, return JSON error responses from `ProjectServlet`, and replace placeholder alert/table messages (*"Project saving is not connected yet..."*) with real server error messages and `401` login redirects.

### P2 – Medium-Priority Bugs
- [ ] **Add Date Order Validation Across Modules**
  - Reject `expectedEndDate < startDate` in `ProjectServlet`, `validUntil < estimateDate` in `BOQServlet`, and `dueDate < invoiceDate` in `InvoiceServlet`.
- [ ] **Fix `BOQServlet.doGet` Error Code on Invalid `estimateId`** (`BOQServlet.java:119`)
  - Return `400 Bad Request` on `NumberFormatException` instead of `500`.
- [ ] **Set Explicit `BigDecimal` Scale & `RoundingMode.HALF_UP` in `BOQServlet`** (`BOQServlet.java:281-292`)
  - Match `DECIMAL(15,2)` database columns cleanly during contingency and GST calculations.
- [ ] **Fix `estimates.html` `preparedBy` Field Mismatch** (`estimates.html:330-332`, `BOQServlet.java:314`)
  - Either display the logged-in user's name (read-only) and return `preparedByName` in `GET /boq-data?estimateId=X`, instead of accepting an ignored text field.

---

## 2. Remaining Tasks on Partially Built Modules

### P1 – High Priority
- [ ] **Dashboard Backend (`DashboardServlet` -> `GET /dashboard-data`)**
  - Query live KPIs from `projects`, `invoices`, and `payments`: `activeProjects`, `completedProjects`, `totalProjectValue`, `pendingInvoices`, `pendingPayments`, `totalBilled`, `totalReceived`, `overdueAmount`.
  - Return logged-in user's `fullName` and `role` from session so `dashboard.html` and `invoices.html` stop showing hardcoded `"BuildSync Admin"`.
  - Return live project progress list, upcoming deadlines (`expected_end_date`), recent activity feed, and real chart series (replacing hardcoded Chart.js arrays in `dashboard.js` and wiring the `#costPeriod` filter).
- [ ] **Complete Project Management CRUD (`projects.html`, `ProjectServlet.java`)**
  - Add `PUT /projects-data` (edit project name, client, dates, `actual_end_date`, budget, status, description, `manager_id`).
  - Add `DELETE /projects-data?id=...` with dependency checks (prevent or guard deletion if estimates/invoices/designs exist).
  - Add Project Detail view showing linked client, manager, estimates, invoices, and payment totals.
- [ ] **Build Dedicated Client Management Module (`clients.html`, `ClientServlet.java`)**
  - Create `clients.html` (currently `404` from all sidebars).
  - Expand `GET /clients-data` to return `email`, `phone`, `address`, `created_at`, and project count; add `PUT` (edit) and `DELETE` (with active-project check).
- [ ] **Complete Estimation & BOQ Module (`estimates.html`, `BOQServlet.java`)**
  - Add list/selector of all estimates for a selected project (not only the latest one).
  - Add `DELETE /boq-data?estimateId=...` (checking `invoices.estimate_id` references first).
  - Implement **Labour & Overheads**, **Equipment Cost**, and **Other Expenses** tabs and persist `labour_cost`, `equipment_cost`, `other_cost` instead of hardcoding `0`.
  - Implement Estimate status workflow (`Draft` -> `Submitted` -> `Approved` / `Rejected`).
- [ ] **Enhance Billing & Invoices (`invoices.html`, `InvoiceServlet.java`)**
  - Allow linking an invoice to an approved estimate (`invoices.estimate_id`, currently hardcoded `NULL`).
  - Add status filter dropdown and printable/PDF invoice view.
  - Reconcile `invoices.paid_amount` with the `payments` ledger once Payment Management is implemented.

---

## 3. Missing ERP Modules & Features

### P1 – High Priority
- [ ] **Payment Management Module (`payments.html`, `PaymentServlet.java` -> `/payments-data`)**
  - Record payments against `Issued` / `Partially Paid` / `Overdue` invoices (`payment_date`, `amount`, `payment_method`, `transaction_reference`, `notes`, `recorded_by`).
  - Transactionally update `invoices.paid_amount` and automatically recalculate `invoices.status` (`Partially Paid` / `Paid`) when payments are added, edited, or reversed.
  - Prevent overpayment (`paid_amount + new_payment > total_amount`).
- [ ] **User Management & Role-Based Access Control (`users.html` / `settings.html`, `UserServlet.java`)**
  - Admin UI/API to list users, create users (with BCrypt hashing), assign roles (`Admin`, `Manager`, `Design Engineer`, `Project Engineer`, `Purchase Staff`, `Accounts Staff`), activate/deactivate accounts, and reset passwords.
  - Enforce RBAC in backend servlets/filters based on `session.getAttribute("role")` (e.g., only `Admin`/`Accounts Staff` manage invoices & payments; only `Admin` manages users; `Design Engineer` submits designs).
  - Self-service profile & password change in `settings.html` (currently `404`).

### P2 – Medium Priority
- [ ] **Reports & Analytics Module (`reports.html`, `ReportServlet.java`)**
  - Project financial summary (Budget vs Estimated Cost vs Billed vs Paid vs Outstanding).
  - Overdue invoices / receivables aging report.
  - Client-wise billing & payment report.
  - CSV / print export for all reports.
- [ ] **Design & Drawing Management Module (`designs.html`, `DesignServlet.java`)**
  - Leverage existing `designs` table: upload/store engineering drawings safely outside webroot (with MIME/extension/size validation), track versions, and manage review workflow (`Draft` -> `Submitted` -> `Under Review` -> `Revision Required` / `Approved` / `Rejected`).
- [ ] **Activity / Audit Logging**
  - Add an `activity_logs` table (via a separate migration SQL script) and record key create/update/delete/approval actions to power Dashboard "Recent Activity" and audit trails.
- [ ] **Login Quality-of-Life Features**
  - Either implement or remove dead UI controls (`#rememberMe`, `#forgotPassword`) on `index.html`.
  - Handle expired sessions gracefully across all pages (redirect to `index.html?error=session_expired` on `401`).

---

## 4. Technical & Architectural Improvements

### P2 – Medium Priority
- [ ] **Standardize Frontend Layout & Navigation**
  - Unify `projects.html` and `estimates.html` with the shared `dashboard.css` sidebar/topbar, consistent navigation links, and working Logout/Profile menus.
  - Extract inline JavaScript from `projects.html`, `estimates.html`, and `invoices.html` into dedicated `src/main/webapp/js/*.js` files.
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
