# BuildSync – Construction Project Management ERP System

## Project Overview

BuildSync is a web-based Construction Project Management ERP System developed to manage construction activities, projects, clients, designs, estimations/BOQ, billing/invoices, payments, reports, and users through a centralized application.

## Technology Stack

- Frontend: HTML5, CSS3, Vanilla JavaScript (Bootstrap Icons, Chart.js)
- Backend: Java 17 Servlets (`javax.servlet-api 4.0.1` for Apache Tomcat 9)
- Database: MariaDB / MySQL (`buildsync_db`)
- Database Connectivity: JDBC (`mariadb-java-client`)
- Password Security: BCrypt (`jbcrypt`)
- Build Tool: Apache Maven (`war` packaging)
- Server: Apache Tomcat 9
- Development Environment: Visual Studio Code

## Main Modules

- Dashboard (Live KPIs, Financial & Project-Status Charts, Recent Projects & Invoices)
- Project Management
- Client Management
- Design Management
- Estimation and BOQ
- Billing and Invoices
- Payment Management
- Reports and CSV Export
- User Management
- Account Settings

## Project Setup

### Prerequisites

Install the following software:

- Java JDK 17 (`maven.compiler.release=17`)
- Apache Maven
- Apache Tomcat 9 (`javax.servlet`)
- MariaDB (e.g., via XAMPP) or MySQL 8+/9+
- Visual Studio Code (or any Java IDE)

Refer to `pom.xml` for exact dependency versions.

### Database Setup

1. Start MariaDB (XAMPP) or MySQL.
2. Create a database named `buildsync_db`.
3. Import `buildsync_db.sql` (located in the repository root) using phpMyAdmin or the MariaDB/MySQL command line.
4. Configure your local database credentials (do **not** edit Java source files):
   - **Default XAMPP MariaDB (blank `root` password):** Works out of the box with no extra configuration (`jdbc:mariadb://localhost:3306/buildsync_db`, user `root`, blank password).
   - **Option A – Environment variables:** Set `BUILDSYNC_DB_PASSWORD` (and optionally `BUILDSYNC_DB_URL`, `BUILDSYNC_DB_USER`) and restart Apache Tomcat.
   - **Option B – Local properties file (excluded from Git):** Copy `src/main/resources/db.properties.example` to `src/main/resources/db.local.properties`, enter your local credentials, and rebuild the WAR.
   - **Option C – External config file:** Point `BUILDSYNC_DB_CONFIG` (or `-Dbuildsync.db.config=...`) to a local `.properties` file outside the repository.
5. **Standalone MySQL 8+ / 9+ Note:** If you use standalone MySQL (instead of XAMPP MariaDB) with `caching_sha2_password` authentication and see `RSA public key is not available client side`, append `?allowPublicKeyRetrieval=true` to your local `db.url` or `BUILDSYNC_DB_URL`:

   ```properties
   db.url=jdbc:mariadb://localhost:3306/buildsync_db?allowPublicKeyRetrieval=true
   ```

### Initial Admin Account & Password Hash Generation

- The root `buildsync_db.sql` dump seeds an initial active Admin account with email **`admin@buildsync.com`**.
- If you are setting up a fresh clone and need to set or reset the local admin password, generate a BCrypt hash using the built-in CLI helper:

  ```bash
  mvn compile exec:java -Dexec.mainClass="com.buildsync.test.GeneratePasswordHash"
  ```

  Then update the `password_hash` column in your local `buildsync_db.users` table with the generated `$2a$12$...` hash (never commit local passwords or hashes to Git).

### Application Setup

1. Clone the repository.
2. Open the project folder in Visual Studio Code (or a terminal).
3. Complete the Database Setup steps above.
4. Build the WAR package using:

   ```bash
   mvn clean package
   ```

5. Deploy `target/BuildSync.war` to Apache Tomcat 9's `webapps/` directory.
6. Start Apache Tomcat 9.

### Application URL

`http://localhost:8080/BuildSync/`

The application context path may depend on your Tomcat deployment configuration.

## Database

- Database name: `buildsync_db`
- Schema and initial seed export: `buildsync_db.sql` (repository root, 8 InnoDB tables: `users`, `clients`, `projects`, `designs`, `estimates`, `boq_items`, `invoices`, `payments`).

## Collaboration

This project is maintained using Git and GitHub to support collaborative development and version control.

Contributors should pull the latest changes before starting work and commit their changes regularly.

## Note

Each developer must configure their own local database credentials and development environment. Never commit passwords, access tokens, or `db.local.properties` / `.env` files to the repository.
