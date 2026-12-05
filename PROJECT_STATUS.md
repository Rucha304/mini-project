# BuildSync – Project Status Report

> **Repository:** `Rucha304/mini-project` (branch `main`)
> **Audit Basis:** Direct inspection of all source files, `pom.xml`, `buildsync_db.sql`, and live read-only runtime verification against Apache Tomcat 9.
> **Last Updated:** 2026-12-05

---

## 1. Project Overview

**BuildSync** is a web-based Construction Project Management ERP System designed to manage engineering projects, clients, designs, BOQ/cost estimations, billing/invoices, payments, reports, and users.

At its current stage, BuildSync is an **early-to-mid MVP**:
- Core infrastructure (Maven WAR build, portable JDBC connectivity, BCrypt login/session creation) is operational.
- **Projects (Create/Read)**, **Clients (Create/List via modal)**, **BOQ/Estimation (Create/Load Latest/CSV Export)**, and **Billing & Invoices (Full CRUD)** are connected to the database and working at runtime.
- **Dashboard data**, **dedicated Clients page**, **Payments**, **Designs**, **Reports**, **User Management**, **Settings**, and **Role-Based Access Control (RBAC)** are **not yet implemented**.

---

## 2. Technology Stack

Verified from `pom.xml` and the deployed runtime:

| Layer | Technology / Version | Notes |
| --- | --- | --- |
| **Language** | Java 17 (`maven.compiler.release=17`) | Source encoding `UTF-8` |
| **Build Tool** | Apache Maven (`war` packaging -> `target/BuildSync.war`) | `maven-compiler-plugin 3.13.0`, `maven-war-plugin 3.4.0`, `exec-maven-plugin 3.5.0` |
| **Server / Servlet API** | Apache Tomcat 9 (`javax.servlet-api 4.0.1`, `provided`) | Annotation-based servlets (`@WebServlet`), no `web.xml` |
| **Database** | MariaDB / MySQL (`buildsync_db`, InnoDB, `utf8mb4_general_ci`) | Dump exported from MariaDB `10.4.32`; compatible with MySQL via MariaDB JDBC driver |
| **Database Connectivity** | JDBC (`org.mariadb.jdbc:mariadb-java-client:3.5.3`) | Raw `DriverManager` per request (no connection pool yet) |
| **Password Hashing** | `org.mindrot:jbcrypt:0.4` | `$2a$12$` BCrypt hashes |
| **JSON Serialization** | `com.google.code.gson:gson:2.11.0` | Used in `ProjectServlet`, `BOQServlet`, `InvoiceServlet` |
| **Frontend** | Static HTML5, CSS3, Vanilla JavaScript | Uses CDN assets: Bootstrap 5.3.3 (`index.html`, `projects.html`), Bootstrap Icons 1.11.3, Chart.js (`dashboard.html`) |

---

## 3. Architecture

### Current Structure

```text
mini-project/
├── pom.xml
├── buildsync_db.sql                       # Schema + initial seed export (8 tables)
├── README.md
├── .gitignore
└── src/main/
    ├── java/com/buildsync/
    │   ├── controller/
    │   │   ├── LoginServlet.java          # POST /login
    │   │   ├── LogoutServlet.java         # GET/POST /logout
    │   │   ├── ProjectServlet.java        # GET/POST /projects-data, /clients-data
    │   │   ├── BOQServlet.java            # GET/POST /boq-data
    │   │   └── InvoiceServlet.java        # GET/POST/PUT/DELETE /invoices-data
    │   ├── database/
    │   │   └── DBConnection.java          # Portable JDBC configuration loader
    │   ├── filter/
    │   │   └── AuthFilter.java            # @WebFilter("/*") session guard for protected pages & APIs
    │   └── test/
    │       ├── GeneratePasswordHash.java  # CLI utility for BCrypt hashes
    │       └── TestConnection.java        # CLI utility for DB connectivity check
    ├── resources/
    │   └── db.properties.example          # Template for local gitignored db.local.properties
    └── webapp/
        ├── index.html                     # Login page
        ├── dashboard.html                 # Admin dashboard UI (static/unconnected data)
        ├── projects.html                  # Project Management + inline New Client modal
        ├── estimates.html                 # Estimation & BOQ editor
        ├── invoices.html                  # Billing & Invoices management
        ├── css/
        │   ├── style.css                  # Login page styling
        │   └── dashboard.css              # Shared dashboard/invoice layout styling
        ├── js/
        │   ├── script.js                  # Login password visibility toggle
        │   └── dashboard.js               # Dashboard UI interactions, dummy charts, fetch /dashboard-data
        └── assets/
            └── Screenshot 2026-10-07 093637.png
```

### Architectural Patterns & Gaps
- **Pattern:** Static HTML pages communicate with `@WebServlet` JSON endpoints via `fetch()` using session cookies (`JSESSIONID`), except login which uses a standard HTML form `POST /login` with server-side redirect (`302`).
- **No Service/DAO Layer:** SQL queries, business validation, and HTTP serialization all live directly inside servlet classes.
- **No `web.xml` / RBAC Filter:** `AuthFilter` (`@WebFilter("/*")`) now enforces session authentication on all protected HTML pages and data APIs without creating sessions, though there is still no `web.xml`, custom error pages, or Role-Based Access Control (RBAC).
- **Portable Database Configuration:** `DBConnection.java` resolves credentials without modifying Java code, checking in order:
  1. External properties file (`-Dbuildsync.db.config` or `BUILDSYNC_DB_CONFIG`)
  2. Gitignored classpath file `src/main/resources/db.local.properties`
  3. Java system properties (`buildsync.db.url`, `buildsync.db.user`, `buildsync.db.password`)
  4. Environment variables (`BUILDSYNC_DB_URL`, `BUILDSYNC_DB_USER`, `BUILDSYNC_DB_PASSWORD`)
  5. Default XAMPP MariaDB settings (`jdbc:mariadb://localhost:3306/buildsync_db`, user `root`, blank password `""`)

---

## 4. Existing Modules & Actual Status

Status values reflect **verified runtime behavior**, not merely file existence:
- **Complete:** Fully implemented frontend + backend + DB, working end-to-end.
- **Partially Complete:** Core path works, but key CRUD operations, workflows, validation, or integration are missing or buggy.
- **UI Only / Stub:** Frontend file exists, but backend endpoint is missing or data is hardcoded.
- **Not Implemented:** Referenced in README, navigation links, or DB schema, but neither UI nor servlet exists.

| Module | Status | Frontend Files | Backend Endpoints | Verified Runtime Behavior |
| --- | --- | --- | --- | --- |
| **Portable DB Config** | **Complete** | `db.properties.example` | `DBConnection.java` | Connects cleanly via env vars, local properties, or blank XAMPP default. |
| **Authentication & Sessions** | **Partially Complete** | `index.html`, `js/script.js` | `POST /login` (`LoginServlet`), `GET`/`POST /logout` (`LogoutServlet`), `@WebFilter("/*")` (`AuthFilter`) | Valid login returns `302 -> /dashboard.html` with `JSESSIONID`; invalid login returns `302 -> /index.html?error=invalid`. `LogoutServlet` invalidates sessions via `getSession(false)`, clears `JSESSIONID` (`Path=<contextPath>`, `HttpOnly`, `Max-Age=0`), sets no-cache headers, and redirects to `/index.html`. `AuthFilter` protects `dashboard.html`, `projects.html`, `estimates.html`, `invoices.html` (`302 -> /index.html`, no-cache headers) and all 4 data APIs (`401 JSON`). **Missing:** RBAC, login error display, Remember Me / Forgot Password. |
| **Dashboard** | **UI Only / Stub** | `dashboard.html`, `js/dashboard.js` | *None* (`GET /dashboard-data` -> **`404`**) | Page renders, but KPI cards stay `0`, charts use hardcoded dummy arrays, and panels display *"Dashboard data is not connected yet."* |
| **Project Management** | **Partially Complete** | `projects.html` | `GET`, `POST /projects-data` (`ProjectServlet`) | Listing, searching, status filtering, and creating projects work (`200`/`201`, `401` unauth). **Missing:** Edit (`PUT`), Delete (`DELETE`), project detail view, manager assignment, `Cancelled` status handling. |
| **Client Management** | **Partially Complete** | Modal in `projects.html` (`clients.html` -> **`404`**) | `GET`, `POST /clients-data` (`ProjectServlet`) | Listing client IDs/names and creating clients via `projects.html` modal work. **Missing:** Dedicated `clients.html` page, full client fields in `GET`, Edit, Delete. |
| **Estimation & BOQ** | **Partially Complete** | `estimates.html` | `GET`, `POST /boq-data` (`BOQServlet`) | Adding/editing/deleting items in UI, saving new estimate + BOQ items transactionally, loading latest saved estimate for a project, print preview, and CSV export work. **Missing:** Edit/update saved estimate (`PUT`), Delete (`DELETE`), multiple estimates per project selector, Labour/Other/Equipment cost entry, approval workflow. Contains broken HTML (`<nav>` unclosed) and dead links. |
| **Billing & Invoices** | **Partially Complete** *(most complete)* | `invoices.html` | `GET`, `POST`, `PUT`, `DELETE /invoices-data` (`InvoiceServlet`) | Full CRUD works with strict amount/status validation, null/missing/empty `dueDate` handling in `doPost` and `doPut`, and payment-reference delete guard (`409`). Summary cards and search work. **Missing:** Estimate linkage (`estimate_id` hardcoded `NULL`), invoice print/PDF, status filter, `payments` ledger sync. Has HTML markup bugs in `invoices.html`. |
| **Payment Management** | **Not Implemented** | `payments.html` -> **`404`** | *None* | `payments` table exists in DB and `InvoiceServlet` checks it before deleting an invoice, but no UI or servlet exists. |
| **Design Management** | **Not Implemented** | *None* | *None* | `designs` table exists in DB (`buildsync_db.sql`), but no page, navigation link, servlet, or file upload exists. |
| **Reports** | **Not Implemented** | `reports.html` -> **`404`** | *None* | Listed in `README.md` and linked from `dashboard.html`, but not built. |
| **User Management & Settings** | **Not Implemented** | `settings.html` -> **`404`** | *None* | `users` table supports 6 roles and `Active`/`Inactive` status, but users can only be created via CLI `GeneratePasswordHash` + manual SQL. |

---

## 5. Database Structure (`buildsync_db`)

Defined in `buildsync_db.sql` (8 InnoDB tables, `utf8mb4_general_ci`):

| Table | Primary Key | Foreign Keys | Key Columns / Constraints | Used By Backend? |
| --- | --- | --- | --- | --- |
| `users` | `user_id` | — | `email` (`UNIQUE`), `password_hash`, `role` ENUM (6 roles), `status` ENUM (`Active`, `Inactive`) | Yes (`LoginServlet` read-only) |
| `clients` | `client_id` | — | `client_name`, `email`, `phone`, `address` | Yes (`ProjectServlet` list/create) |
| `projects` | `project_id` | `client_id -> clients`, `manager_id -> users` | `project_name`, `start_date`, `expected_end_date`, `actual_end_date`, `budget`, `status` ENUM (6 values) | Yes (`ProjectServlet` list/create; `manager_id` & `actual_end_date` unused) |
| `estimates` | `estimate_id` | `project_id -> projects`, `prepared_by -> users` | `estimate_no` (`UNIQUE`), `material_cost`, `labour_cost`, `equipment_cost`, `other_cost`, `total_cost`, `contingency_percent`, `gst_percent`, `status` ENUM (4 values) | Yes (`BOQServlet` list/detail/create; `labour_cost`, `equipment_cost`, `other_cost` hardcoded `0`; `status` hardcoded `'Draft'`) |
| `boq_items` | `item_id` | `estimate_id -> estimates` (`ON DELETE CASCADE`, `ON UPDATE CASCADE`) | `section_name`, `item_description`, `specification`, `unit`, `quantity`, `rate`, `sort_order` | Yes (`BOQServlet` detail/create) |
| `invoices` | `invoice_id` | `project_id -> projects`, `estimate_id -> estimates`, `created_by -> users` | `invoice_number` (`UNIQUE`), `invoice_date`, `due_date`, `total_amount`, `paid_amount`, `status` ENUM (6 values) | Yes (`InvoiceServlet` full CRUD; `estimate_id` hardcoded `NULL`) |
| `payments` | `payment_id` | `invoice_id -> invoices`, `recorded_by -> users` | `payment_date`, `amount`, `payment_method` ENUM (5 values), `transaction_reference`, `notes` | Read-only count check in `InvoiceServlet.doDelete` |
| `designs` | `design_id` | `project_id -> projects`, `submitted_by -> users`, `reviewed_by -> users` | `design_name`, `file_path`, `version`, `status` ENUM (6 values) | **No** (unused) |

### Schema Gaps Relative to Existing Frontend Expectations
- `dashboard.js` expects `project.progress`, `project.projectCode`, and an `activities` feed (`description`, `userName`, `time`), none of which currently have supporting columns/tables in `buildsync_db.sql`.

---

## 6. Completed Functionality (Verified Working)

1. **Maven Build & WAR Packaging:** `mvn clean package` compiles all 9 Java classes under Java 17 and builds `target/BuildSync.war` cleanly.
2. **Portable Database Connectivity (`DBConnection.java`):** Supports per-machine credentials without source edits while maintaining blank-password XAMPP compatibility.
3. **User Login & Logout (`LoginServlet.java`, `LogoutServlet.java`):** Validates active users with BCrypt, rotates session IDs (`request.changeSessionId()`), stores session attributes, and supports `GET`/`POST /logout` with server-side session invalidation, `JSESSIONID` cookie clearing, and no-cache redirect to `/index.html`.
4. **Centralized Page & API Session Protection (`AuthFilter.java`):** Enforces session authentication (`userId` attribute via `getSession(false)`) across `dashboard.html`, `projects.html`, `estimates.html`, `invoices.html` (`302 -> /index.html`, no-cache headers) and `/projects-data`, `/clients-data`, `/boq-data`, `/invoices-data` (`401 JSON`), while keeping `/index.html`, `POST /login`, and static assets publicly accessible.
5. **Projects List & Create (`projects.html` + `ProjectServlet`):** Displays joined project/client data, filters by search term and status, and saves new projects.
6. **Quick Client Registration (`projects.html` modal + `ProjectServlet`):** Adds new clients to `clients` and auto-selects them in the project form.
7. **BOQ Estimation Builder (`estimates.html` + `BOQServlet`):** Dynamic section-grouped BOQ item entry, live contingency/GST calculation, transactional DB persistence (`estimates` + `boq_items`), loading the latest estimate for a project, print preview, and CSV export (`BuildSync-BOQ.csv`).
8. **Invoice Full CRUD (`invoices.html` + `InvoiceServlet`):** Create, list, search, edit, and delete invoices with server-side financial/status consistency validation and summary KPIs.

---

## 7. Known Issues, Bugs & Technical Limitations

### Security & Authentication Issues
1. **No Role-Based Access Control (RBAC):** `session.getAttribute("role")` is never checked by any servlet; every authenticated user has full write/delete access to all implemented endpoints.
2. **No CSRF Protection & No Session Timeout/Expiry Redirect:** Frontend pages show misleading fallback errors on `401` instead of redirecting to `index.html`.
3. **Sensitive Debug Logging:** `LoginServlet.java:64-65` and `ProjectServlet.java:35-39` log raw `JSESSIONID` values to stdout.

### Functional & Code Bugs
4. **Login Error Not Shown (`index.html` / `js/script.js`):** `?error=invalid` query parameter is never parsed or rendered in `#formMessage`.
5. **Dead Login Controls (`index.html`):** `#rememberMe` checkbox and `#forgotPassword` link have no implementation.
6. **Broken Navigation Links (`HTTP 404` / `#`):**
   - `clients.html`, `payments.html`, `reports.html`, and `settings.html` return `HTTP 404`.
   - `estimates.html:297-298` has `href="#"` for `Billing & Invoices` and `Payments`.
9. **Unclosed HTML Tags:**
   - `estimates.html:292`: `<nav class="sidebar">` is never closed with `</nav>` before `<main>`.
   - `invoices.html:455`: `<div class="form-grid">` is never closed before `.form-actions` / `</form>`.
   - `invoices.html:530`: Stray empty `<div class="invoice-panel" id="allInvoicesPanel"></div>` nested inside the outer panel.
10. **Cannot Re-Save Loaded Estimate (`estimates.html` + `BOQServlet`):** `BOQServlet` only supports `POST` (insert). Re-saving a loaded estimate fails with `HTTP 500` due to `UNIQUE KEY uq_estimates_estimate_no`. Switching to a project without an estimate also fails to clear previously loaded BOQ items.
11. **Invoice Form State Bug (`invoices.html:626`):** Clicking "Create Invoice" after clicking "Edit" does not reset `currentEditingInvoiceId` or the form heading, causing an unintended `PUT` update instead of `POST` create.
13. **Invoice Table Error `colspan` Mismatch (`invoices.html:698`):** Error row uses `colspan="9"` on a 10-column table; unused dead `const invoice` object in submit handler (`invoices.html:888-894`).
14. **Duplicate Invoice Number Returns `500`:** `InvoiceServlet` catches SQL unique-key violation as generic `500` instead of `409 Conflict`.
15. **Project Status Mismatches (`projects.html` + `ProjectServlet.java`):** `statusFilter` omits `Created` and `Cancelled`; `ProjectServlet.saveProject()` rejects `Cancelled` even though the DB schema allows it; error catch blocks show outdated placeholder messages (`"Project saving is not connected yet..."`).

### Architectural & Operational Limitations
16. **No Connection Pooling & JDBC Driver Leak Warning:** `DBConnection` opens a raw connection per request, and Tomcat logs a warning on undeploy (`The web application [BuildSync] registered the JDBC driver [org.mariadb.jdbc.Driver] but failed to unregister it`).
17. **Inconsistent Error Formats:** `ProjectServlet` uses `response.sendError(...)` (HTML response), whereas `BOQServlet` and `InvoiceServlet` return JSON `{ "message": "..." }`.
18. **Inconsistent UI Chrome:** `projects.html` lacks the sidebar/topbar and loads Bootstrap 5; `estimates.html` uses a completely different standalone layout/CSS; `dashboard.html` and `invoices.html` share `dashboard.css`.
19. **No Automated Tests:** `src/test/` does not exist; CLI helper classes (`TestConnection`, `GeneratePasswordHash`) live in `src/main/java` and are packaged inside `BuildSync.war`.
20. **External CDN Dependency:** Bootstrap, Bootstrap Icons, and Chart.js are loaded from `cdn.jsdelivr.net`, so offline environments lose icons/charts/Bootstrap styles.
