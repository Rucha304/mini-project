# BuildSync – Construction Project Management ERP System

## Project Overview

BuildSync is a web-based Construction Project Management ERP System developed to manage construction activities, projects, clients, estimations, billing, payments and reports through a centralized application.

## Technology Stack

- Frontend: HTML, CSS, JavaScript
- Backend: Java Servlets
- Database: MariaDB
- Database Connectivity: JDBC
- Build Tool: Apache Maven
- Server: Apache Tomcat
- Development Environment: Visual Studio Code

## Main Modules

- Dashboard
- Client Management
- Project Management
- Estimation and BOQ
- Billing and Invoices
- Payment Management
- Reports
- User Management

## Project Setup

### Prerequisites

Install the following software:

- Java JDK (compatible version)
- Apache Maven
- Apache Tomcat (compatible version)
- MariaDB
- Visual Studio Code

Refer to `pom.xml` for the project's Java and dependency versions.

### Database Setup

1. Start MariaDB.
2. Create a database named `buildsync_db`.
3. Import the SQL file provided in the database folder using phpMyAdmin or the MariaDB command line.
4. Configure your local database credentials in the application's database connection configuration.

### Application Setup

1. Clone the repository.
2. Open the project folder in Visual Studio Code.
3. Allow Maven to download dependencies.
4. Configure the database connection.
5. Build the project using:

   `mvn clean package`

6. Deploy the generated WAR file from the `target` folder to Apache Tomcat.
7. Start Tomcat.

### Application URL

`http://localhost:8080/BuildSync/`

The application context path may depend on the deployment configuration.

## Database

Database name: `buildsync_db`

The database export is provided separately in the `database` folder.

## Collaboration

This project is maintained using Git and GitHub to support collaborative development and version control.

Contributors should pull the latest changes before starting work and commit their changes regularly.

## Note

Each developer must configure their own local database credentials and development environment. Never commit passwords, access tokens or other private credentials to the repository.
