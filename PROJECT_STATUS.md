# BuildSync – Project Status Report

> **Repository:** `Rucha304/mini-project` (branch `main`)
> **Audit Basis:** Direct inspection of all source files, `pom.xml`, `buildsync_db.sql`, and live read-only runtime verification against Apache Tomcat 9.
> **Last Updated:** 2026-12-06

---

## 1. Project Overview

**BuildSync** is a web-based Construction Project Management ERP System designed to manage engineering projects, clients, designs, BOQ/cost estimations, billing/invoices, payments, reports, and users.

At its current stage, **all core BuildSync ERP modules are implemented, integrated, and presentation-ready end-to-end**:
- Core infrastructure (Maven WAR build under Java 17, portable JDBC connectivity, BCrypt login/logout, visible invalid-login feedback, and `AuthFilter` session protection across all 10 protected pages and 10 data APIs) is operational.
- **Dashboard**, **Project Management**, **Client Management**, **Design Management**, **BOQ / Estimation**, **Billing & Invoices**, **Payment Management**, **Reports & CSV Export**, **User Management**, and **Account Settings** are all connected to `buildsync_db`, share a unified responsive ERP shell (`css/dashboard.css`) with consistent 9-module sidebar navigation and zero `404` links, and pass live Tomcat 9 API and browser verification with zero console errors.
- Optional future enhancements (Role-Based Access Control enforcement per servlet, binary file upload for designs, HikariCP connection pooling, automated JUnit tests, and activity audit logs) are tracked in `TASKS.md`.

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
    │   │   ├── DashboardServlet.java      # GET /dashboard-data
    │   │   ├── ProjectServlet.java        # GET/POST/PUT/DELETE /projects-data, GET /project-managers
    │   │   ├── ClientServlet.java         # GET/POST/PUT/DELETE /clients-data
    │   │   ├── DesignServlet.java         # GET/POST/PUT/DELETE /designs-data
    │   │   ├── BOQServlet.java            # GET/POST/PUT /boq-data
    │   │   ├── InvoiceServlet.java        # GET/POST/PUT/DELETE /invoices-data
    │   │   ├── PaymentServlet.java        # GET/POST/DELETE /payments-data
    │   │   ├── ReportServlet.java         # GET /reports-data (JSON & CSV)
    │   │   └── UserServlet.java           # GET/POST/PUT/DELETE /users-data (safe profile & BCrypt)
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
        ├── index.html                     # Login page (with invalid-login alert feedback)
        ├── dashboard.html                 # Live KPI Dashboard, real charts, recent projects/invoices
        ├── projects.html                  # Project Management (full CRUD, details, manager assignment, quick client modal)
        ├── clients.html                   # Client Management (full CRUD, details, linked projects)
        ├── designs.html                   # Design Management (full CRUD, details, project links, 6 approval statuses)
        ├── estimates.html                 # Estimation & BOQ editor (unified ERP layout)
        ├── invoices.html                  # Billing & Invoices management
        ├── payments.html                  # Payment Management (record/view/reverse payments, invoice balance sync)
        ├── reports.html                   # Reports & Analytics (6 reports, date/status/search filters, CSV export)
        ├── users.html                     # User Management (CRUD, roles, activate/deactivate, safety guards)
        ├── settings.html                  # Account Settings (current user profile & password update)
        ├── css/
        │   ├── style.css                  # Login page styling
        │   └── dashboard.css              # Shared ERP layout styling
        ├── js/
        │   ├── script.js                  # Login password toggle & ?error=invalid error alert
        │   ├── dashboard.js               # Live Dashboard data, Chart.js financial & status charts
        │   ├── projects.js                # Project Management UI, modals, filters, API integration
        │   ├── clients.js                 # Client Management UI, modals, search, API integration
        │   ├── designs.js                 # Design Management UI, modals, filters, API integration
        │   ├── payments.js                # Payment Management UI, modals, filters, invoice sync
        │   ├── reports.js                 # Reports tabs, filters, table rendering, CSV export trigger
        │   ├── topbar-profile.js          # Shared dynamic topbar user name & role sync
        │   └── users.js                   # User Management UI, modals, filters, status toggle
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
| **Authentication & Sessions** | **Complete** | `index.html`, `js/script.js` | `POST /login` (`LoginServlet`), `GET`/`POST /logout` (`LogoutServlet`), `@WebFilter("/*")` (`AuthFilter`) | Valid login returns `302 -> /dashboard.html` with `JSESSIONID`; invalid/inactive login returns `302 -> /index.html?error=invalid` or `?error=inactive` and displays a clear error alert in `#formMessage`. `LogoutServlet` invalidates sessions via `getSession(false)`, clears `JSESSIONID`, sets no-cache headers, and redirects to `/index.html`. `AuthFilter` protects all 10 ERP HTML pages and all 10 data APIs, and immediately revokes active sessions upon account deactivation/deletion (zero per-request DB overhead via in-memory revocation map + 30s fallback check). |
| **Dashboard** | **Complete** | `dashboard.html`, `js/dashboard.js` | `GET /dashboard-data` (`DashboardServlet`) | Displays live SQL-aggregated KPIs (total/active/completed projects, clients, estimates, invoices, total invoiced, payments received, outstanding, overdue), real Chart.js financial bar chart (`Last 6 Months` / `This Month`) and 6-status distribution doughnut chart, recent projects, upcoming active deadlines, recent invoices, and logged-in user session identity. |
| **Project Management** | **Complete** | `projects.html`, `js/projects.js` | `GET`, `POST`, `PUT`, `DELETE /projects-data`, `GET /project-managers` (`ProjectServlet`) | Full CRUD + single-project details (`?id=`), quick status updates, manager assignment (`manager_id`), all 6 DB ENUM statuses (`Created`, `Planning`, `In Progress`, `On Hold`, `Completed`, `Cancelled`) with distinct badges, date/budget validation, dependency-safe deletion (`409` if linked to estimates/invoices/designs), real KPI cards, search & status filter, inline quick-client registration, consistent JSON responses, and shared ERP layout. |
| **Client Management** | **Complete** | `clients.html`, `js/clients.js` | `GET`, `POST`, `PUT`, `DELETE /clients-data` (`ClientServlet`) | Dedicated responsive page in shared ERP layout with full CRUD, single-client details (`?id=`) including linked projects list, email/phone/required validation, safe deletion (`409` if linked to existing projects), real KPI cards, live search, and seamless integration with Project create/edit dropdowns. |
| **Design Management** | **Complete** | `designs.html`, `js/designs.js` | `GET`, `POST`, `PUT`, `DELETE /designs-data` (`DesignServlet`) | Full CRUD + View Details modal linked to existing `projects` & `clients`, tracks version, drawing/file path reference, submitter/reviewer assignment, and all 6 DB ENUM approval statuses (`Draft`, `Submitted`, `Under Review`, `Revision Required`, `Approved`, `Rejected`), with live KPIs, search, project & status filters, and server-side FK/input validation. |
| **Estimation & BOQ** | **Complete** *(core workflow)* | `estimates.html` | `GET`, `POST`, `PUT /boq-data` (`BOQServlet`) | Unified with shared `css/dashboard.css` ERP layout; dynamic item entry, live contingency/GST calculation, transactional `POST` create & `PUT` update with unique `estimate_no` protection (`409`), clean form/table reset when switching to a project without a saved estimate (non-blocking feedback banner), item search, print preview, and CSV export (`BuildSync-BOQ.csv`). |
| **Billing & Invoices** | **Complete** *(core workflow)* | `invoices.html` | `GET`, `POST`, `PUT`, `DELETE /invoices-data` (`InvoiceServlet`) | Full transactional CRUD with row-level locking (`FOR UPDATE`), strict payments-ledger reconciliation (`POST` requires `paidAmount = 0` & non-paid status; `PUT` enforces `paidAmount == SUM(payments.amount)` and `totalAmount >= SUM(payments.amount)`, returning `409` on ledger mismatch or payment-referenced cancel/delete), duplicate `invoice_number` `409` handling on `POST`/`PUT`, null/empty `dueDate` handling, read-only synced `paidAmount` UI field, and live summary cards. |
| **Payment Management** | **Complete** | `payments.html`, `js/payments.js` | `GET`, `POST`, `DELETE /payments-data` (`PaymentServlet`) | Records partial and full payments transactionally with `FOR UPDATE` row locking on `invoices`, updates `invoices.paid_amount` and `invoices.status` (`Partially Paid` / `Paid`), blocks overpayment (`400`), cancelled/paid invoice payments (`400`), and duplicate `(invoice_id, transaction_reference)` (`409`), supports payment details (`?id=`), search/method/date filtering, and transactional payment reversal (`DELETE`). |
| **Reports** | **Complete** | `reports.html`, `js/reports.js` | `GET /reports-data` (`ReportServlet`) | Provides 6 live SQL reports (`project-summary`, `project-status`, `client-projects`, `invoices`, `payments`, `outstanding`) with date/status/method/search filters, summary totals, empty-state handling, print support, and server-side CSV export (`format=csv`). |
| **User Management & Settings** | **Complete** | `users.html`, `js/users.js`, `settings.html` | `GET`, `POST`, `PUT`, `DELETE /users-data` (`UserServlet`) | Full user directory (`users.html`) with KPIs, search, role & status filters, create/edit modals, BCrypt password hashing (`gensalt(12)`), activate/deactivate toggle, zero password-hash exposure, safety guards blocking self-deactivation/self-deletion (`400`), last active Admin removal/demotion (`409`), and FK-referenced user deletion (`409`), plus self-service profile & password updates in `settings.html`. |

---

## 5. Database Structure (`buildsync_db`)

Defined in `buildsync_db.sql` (8 InnoDB tables, `utf8mb4_general_ci`):

| Table | Primary Key | Foreign Keys | Key Columns / Constraints | Used By Backend? |
| --- | --- | --- | --- | --- |
| `users` | `user_id` | — | `email` (`UNIQUE`), `password_hash`, `role` ENUM (6 roles), `status` ENUM (`Active`, `Inactive`) | Yes (`LoginServlet`, `UserServlet` full CRUD + profile, `ProjectServlet` active manager list) |
| `clients` | `client_id` | — | `client_name`, `email`, `phone`, `address` | Yes (`ClientServlet` full CRUD + linked project lookup) |
| `projects` | `project_id` | `client_id -> clients`, `manager_id -> users` | `project_name`, `start_date`, `expected_end_date`, `actual_end_date`, `budget`, `status` ENUM (6 values) | Yes (`ProjectServlet` full CRUD including `manager_id`, `actual_end_date`, and FK-safe delete checks) |
| `estimates` | `estimate_id` | `project_id -> projects`, `prepared_by -> users` | `estimate_no` (`UNIQUE`), `material_cost`, `labour_cost`, `equipment_cost`, `other_cost`, `total_cost`, `contingency_percent`, `gst_percent`, `status` ENUM (4 values) | Yes (`BOQServlet` list/detail/create/update; `labour_cost`, `equipment_cost`, `other_cost` hardcoded `0`; `status` hardcoded `'Draft'`) |
| `boq_items` | `item_id` | `estimate_id -> estimates` (`ON DELETE CASCADE`, `ON UPDATE CASCADE`) | `section_name`, `item_description`, `specification`, `unit`, `quantity`, `rate`, `sort_order` | Yes (`BOQServlet` detail/create/update) |
| `invoices` | `invoice_id` | `project_id -> projects`, `estimate_id -> estimates`, `created_by -> users` | `invoice_number` (`UNIQUE`), `invoice_date`, `due_date`, `total_amount`, `paid_amount`, `status` ENUM (6 values) | Yes (`InvoiceServlet` full CRUD + duplicate `409` + payment-ledger guard; `estimate_id` hardcoded `NULL`) |
| `payments` | `payment_id` | `invoice_id -> invoices`, `recorded_by -> users` | `payment_date`, `amount`, `payment_method` ENUM (5 values), `transaction_reference`, `notes` | Yes (`PaymentServlet` full transactional record/list/detail/reverse + `DashboardServlet` + `ReportServlet` + `InvoiceServlet` guards) |
| `designs` | `design_id` | `project_id -> projects`, `submitted_by -> users`, `reviewed_by -> users` | `design_name`, `file_path`, `version`, `status` ENUM (6 values) | Yes (`DesignServlet` full CRUD + project/client/user joins) |

### Schema Integrity Note
- All 8 database tables in `buildsync_db.sql` are actively used by the application with **zero schema modifications** required across Batches 1–3.

---

## 6. Completed Functionality (Verified Working)

1. **Maven Build & WAR Packaging:** `mvn clean package` compiles all 15 Java classes under Java 17 and builds `target/BuildSync.war` cleanly.
2. **Portable Database Connectivity (`DBConnection.java`):** Supports per-machine credentials without source edits while maintaining blank-password XAMPP compatibility.
3. **User Login, Logout & Invalid-Login Feedback (`LoginServlet.java`, `LogoutServlet.java`, `index.html`, `js/script.js`):** Validates active users with BCrypt, rotates session IDs (`request.changeSessionId()`), renders visible invalid-credentials alerts in `#formMessage` on `?error=invalid`, and supports `GET`/`POST /logout` with session invalidation, `JSESSIONID` clearing, and no-cache redirect to `/index.html`.
4. **Centralized Page & API Session Protection (`AuthFilter.java`):** Enforces session authentication (`userId` attribute via `getSession(false)`) across all 10 ERP HTML pages (`302 -> /index.html`, no-cache headers) and all 10 data APIs (`401 JSON`), while keeping `/index.html`, `POST /login`, and static assets publicly accessible.
5. **Live Dashboard (`dashboard.html`, `js/dashboard.js`, `DashboardServlet.java`):** SQL-accurate KPIs, real Chart.js financial bar chart (`Last 6 Months` / `This Month`) and 6-status doughnut chart, recent projects, upcoming active deadlines, and recent invoices.
6. **Project Management (`projects.html`, `js/projects.js`, `ProjectServlet.java`):** Full CRUD (`GET`/`POST`/`PUT`/`DELETE`), single-project detail modal with quick status update, project manager assignment (`GET /project-managers`), all 6 DB ENUM statuses with consistent badges/filters, date and budget validation, dependency-safe deletion (`409` if linked to estimates/invoices/designs), real KPI summary cards, and inline quick client creation.
7. **Client Management (`clients.html`, `js/clients.js`, `ClientServlet.java`):** Dedicated responsive ERP page with full CRUD (`GET`/`POST`/`PUT`/`DELETE`), single-client details with associated projects list, email/phone validation, live search, real KPI summary cards, and safe deletion (`409` when projects are linked).
8. **Design Management (`designs.html`, `js/designs.js`, `DesignServlet.java`):** Full CRUD (`GET`/`POST`/`PUT`/`DELETE`), View Details modal, project & client association, submitter/reviewer assignment, all 6 approval status badges & filters, live KPIs, and server-side FK/input validation.
9. **BOQ Estimation Builder (`estimates.html` + `BOQServlet.java`):** Unified ERP shell (`css/dashboard.css`), dynamic section-grouped BOQ item entry, live contingency/GST calculation, transactional DB create (`POST`) and update (`PUT`) with unique `estimate_no` protection (`409`), clean form/table reset when switching to a project without saved estimates, item filtering, print preview, and CSV export (`BuildSync-BOQ.csv`).
10. **Invoice Full CRUD (`invoices.html` + `InvoiceServlet.java`):** Create, list, search, edit, and delete invoices with clean form markup, Create-after-Edit state reset, duplicate `invoice_number` `409` handling on `POST`/`PUT`, payment-ledger consistency guards (`409`), null `dueDate` handling, and summary KPIs.
11. **Payment Management (`payments.html`, `js/payments.js`, `PaymentServlet.java`):** Record partial and full payments against invoices with transactional `paid_amount` / `status` updates, overpayment and duplicate-reference protection, payment details, search/method/date filtering, and transactional reversal.
12. **Reports & CSV Export (`reports.html`, `js/reports.js`, `ReportServlet.java`):** 6 live SQL reports (Project Summary, Project Status, Client-Wise Projects, Invoices, Payments, Outstanding Payments) with filters, summary strips, print support, and server-side CSV downloads.
13. **User Management & Account Settings (`users.html`, `js/users.js`, `settings.html`, `UserServlet.java`):** Full user directory CRUD with BCrypt password hashing (`gensalt(12)`), role assignment (6 DB ENUM roles), activate/deactivate toggle, zero password-hash exposure, safety guards against self-deactivation/self-deletion (`400`), last active Admin removal/demotion (`409`), and FK-referenced deletion (`409`), plus self-service profile & password management on `settings.html`.

---

## 7. Remaining Technical Limitations & Future Enhancements

### Security & Access Control
1. **Role-Based Access Control (RBAC):** All authenticated users can currently access all protected modules; per-role authorization rules (`session.getAttribute("role")`) were intentionally deferred so existing workflows aren't constrained without an explicit role-permission matrix.
2. **CSRF Protection:** State-changing endpoints rely on session cookies without anti-CSRF tokens.

### Functional Enhancements (Non-Blocking)
3. **Dead Login Controls (`index.html`):** `#rememberMe` checkbox and `#forgotPassword` link remain non-functional UI placeholders.
4. **BOQ / Invoice Optional Enhancements:** Multi-estimate selector per project, `DELETE /boq-data`, dedicated Labour/Equipment/Other cost persistence, and linking invoices to `estimates.estimate_id`.
5. **Design File Upload:** `designs.file_path` currently stores drawing paths/references as validated text rather than binary multipart uploads.

### Architectural & Operational Limitations
6. **No Connection Pooling & JDBC Driver Deregistration:** `DBConnection` opens a raw connection per request, and Tomcat logs a driver-deregistration warning on undeploy.
7. **No Automated Test Suite:** `src/test/` does not exist yet; verification is performed via live Maven + Tomcat 9 + API/browser checks.
8. **External CDN Dependency:** Bootstrap, Bootstrap Icons, and Chart.js load from `cdn.jsdelivr.net`.
