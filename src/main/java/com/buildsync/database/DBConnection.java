
package com.buildsync.database;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Properties;

public class DBConnection {

    private static final String DEFAULT_URL =
            "jdbc:mariadb://localhost:3306/buildsync_db";

    private static final String DEFAULT_USER = "root";

    private static final String DEFAULT_PASSWORD = "";

    private static final String LOCAL_PROPERTIES_RESOURCE = "/db.local.properties";

    public static Connection getConnection() throws SQLException {
        Properties localProps = loadLocalProperties();

        String url = ensureLocalPublicKeyRetrieval(resolveSetting(
                localProps, "db.url", "BUILDSYNC_DB_URL", "buildsync.db.url", DEFAULT_URL));
        String user = resolveSetting(
                localProps, "db.user", "BUILDSYNC_DB_USER", "buildsync.db.user", DEFAULT_USER);
        String password = resolvePassword(localProps);

        try {
            Class.forName("org.mariadb.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new SQLException("MariaDB JDBC Driver not found.", e);
        }

        return DriverManager.getConnection(url, user, password);
    }

    private static Properties loadLocalProperties() throws SQLException {
        Properties props = new Properties();

        String externalConfigPath = System.getProperty("buildsync.db.config");
        if (externalConfigPath == null || externalConfigPath.trim().isEmpty()) {
            externalConfigPath = System.getenv("BUILDSYNC_DB_CONFIG");
        }

        if (externalConfigPath != null && !externalConfigPath.trim().isEmpty()) {
            Path path = Path.of(externalConfigPath.trim());
            if (!Files.isRegularFile(path)) {
                throw new SQLException(
                        "Database configuration file not found: " + externalConfigPath);
            }
            try (InputStream in = Files.newInputStream(path)) {
                props.load(in);
                return props;
            } catch (IOException e) {
                throw new SQLException(
                        "Failed to read database configuration file: " + externalConfigPath, e);
            }
        }

        try (InputStream in = DBConnection.class.getResourceAsStream(LOCAL_PROPERTIES_RESOURCE)) {
            if (in != null) {
                props.load(in);
            }
        } catch (IOException e) {
            throw new SQLException("Failed to read " + LOCAL_PROPERTIES_RESOURCE, e);
        }

        return props;
    }

    private static String resolveSetting(
            Properties props,
            String propKey,
            String envKey,
            String sysPropKey,
            String defaultValue) {

        String value = props.getProperty(propKey);
        if (value != null && !value.trim().isEmpty()) {
            return value.trim();
        }

        value = System.getProperty(sysPropKey);
        if (value != null && !value.trim().isEmpty()) {
            return value.trim();
        }

        value = System.getenv(envKey);
        if (value != null && !value.trim().isEmpty()) {
            return value.trim();
        }

        return defaultValue;
    }

    private static String resolvePassword(Properties props) {
        if (props.containsKey("db.password")) {
            String value = props.getProperty("db.password");
            return value == null ? "" : value;
        }

        String sysProp = System.getProperty("buildsync.db.password");
        if (sysProp != null) {
            return sysProp;
        }

        String envVal = System.getenv("BUILDSYNC_DB_PASSWORD");
        if (envVal != null) {
            return envVal;
        }

        return DEFAULT_PASSWORD;
    }

    /**
     * Enables {@code allowPublicKeyRetrieval=true} for local loopback connections
     * ({@code localhost}, {@code 127.0.0.1}, {@code [::1]}) when not already configured.
     * Required by MariaDB Connector/J 3.x when authenticating against MySQL 8+/9+
     * {@code caching_sha2_password} accounts over a non-TLS local connection (e.g. after
     * a server restart when MySQL's auth cache is cold). Harmless on MariaDB/XAMPP and
     * intentionally not added for remote hosts.
     */
    private static String ensureLocalPublicKeyRetrieval(String url) {
        if (url == null) {
            return null;
        }
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.contains("allowpublickeyretrieval=")
                || lower.contains("serverrsapublickeyfile=")) {
            return url;
        }
        boolean isLocal = lower.contains("://localhost:")
                || lower.contains("://localhost/")
                || lower.contains("://127.0.0.1:")
                || lower.contains("://127.0.0.1/")
                || lower.contains("://[::1]:")
                || lower.contains("://[::1]/");
        if (!isLocal) {
            return url;
        }
        return url + (url.contains("?") ? "&" : "?") + "allowPublicKeyRetrieval=true";
    }
}
