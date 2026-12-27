package com.smart.common.test;

import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

public final class MySqlTestResource implements AutoCloseable {

    private static final String DATABASE_PREFIX = "sp_it_";
    private static final AtomicBoolean STALE_CLEANED = new AtomicBoolean();

    private final String database;
    private final String username;
    private final String password;
    private final String jdbcUrl;
    private final String adminJdbcUrl;
    private final MySQLContainer container;

    MySqlTestResource(String runId, boolean isolated) {
        if (isolated) {
            database = DATABASE_PREFIX + runId;
            username = "test";
            password = "test";
            adminJdbcUrl = null;
            container = new MySQLContainer(DockerImageName.parse("mysql:8.4.13"))
                    .withDatabaseName(database)
                    .withUsername(username)
                    .withPassword(password)
                    .withLabel("com.smart.test-resource", "integration");
            container.start();
            jdbcUrl = container.getJdbcUrl();
        } else {
            database = DATABASE_PREFIX + runId;
            username = "it_" + runId;
            password = UUID.randomUUID().toString();
            adminJdbcUrl = adminJdbcUrl();
            jdbcUrl = jdbcUrl(database);
            container = null;
            try {
                cleanupStaleResources();
                createSharedResources();
            } catch (Exception exception) {
                try {
                    closeSharedResources();
                } catch (Exception cleanupFailure) {
                    exception.addSuppressed(cleanupFailure);
                }
                throw new IllegalStateException("Cannot initialize isolated MySQL test resources", exception);
            }
        }
    }

    public String jdbcUrl() {
        return jdbcUrl;
    }

    public String username() {
        return username;
    }

    public String password() {
        return password;
    }

    public String database() {
        return database;
    }

    @Override
    public void close() throws Exception {
        if (container != null) {
            container.close();
        } else {
            closeSharedResources();
        }
    }

    private void createSharedResources() throws SQLException {
        try (Connection connection = DriverManager.getConnection(adminJdbcUrl, adminUsername(), adminPassword());
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("CREATE DATABASE `" + database + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
            statement.executeUpdate("CREATE USER '" + username + "'@'%' IDENTIFIED BY '" + password + "'");
            statement.executeUpdate("GRANT ALL PRIVILEGES ON `" + database + "`.* TO '" + username + "'@'%'");
        }
    }

    private void closeSharedResources() throws SQLException {
        try (Connection connection = DriverManager.getConnection(adminJdbcUrl, adminUsername(), adminPassword());
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("DROP DATABASE IF EXISTS `" + database + "`");
            statement.executeUpdate("DROP USER IF EXISTS '" + username + "'@'%'");
        }
    }

    private static void cleanupStaleResources() throws SQLException {
        if (!STALE_CLEANED.compareAndSet(false, true)) {
            return;
        }
        try (Connection connection = DriverManager.getConnection(adminJdbcUrl(), adminUsername(), adminPassword());
             Statement statement = connection.createStatement()) {
            List<String> staleDatabases = new ArrayList<>();
            try (ResultSet resultSet = statement.executeQuery("SELECT SCHEMA_NAME FROM INFORMATION_SCHEMA.SCHEMATA")) {
                while (resultSet.next()) {
                    String schema = resultSet.getString(1);
                    if (schema.startsWith(DATABASE_PREFIX)
                            && TestResources.isStaleRunId(schema.substring(DATABASE_PREFIX.length()))) {
                        staleDatabases.add(schema);
                    }
                }
            }
            for (String staleDatabase : staleDatabases) {
                statement.executeUpdate("DROP DATABASE IF EXISTS `" + staleDatabase + "`");
                statement.executeUpdate("DROP USER IF EXISTS 'it_" + staleDatabase.substring(DATABASE_PREFIX.length()) + "'@'%'");
            }
        } catch (SQLException exception) {
            STALE_CLEANED.set(false);
            throw exception;
        }
    }

    private static String jdbcUrl(String database) {
        return adminJdbcUrl() + database + "?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true";
    }

    private static String adminJdbcUrl() {
        String host = TestResources.config("TEST_MYSQL_HOST", TestResources.config("MYSQL_HOST", "127.0.0.1"));
        String port = TestResources.config("TEST_MYSQL_PORT", TestResources.config("MYSQL_PORT", "3306"));
        return "jdbc:mysql://" + host + ":" + port + "/";
    }

    private static String adminUsername() {
        return TestResources.config("TEST_MYSQL_ADMIN_USER", "root");
    }

    private static String adminPassword() {
        return TestResources.config("TEST_MYSQL_ADMIN_PASSWORD", TestResources.config("MYSQL_ROOT_PASSWORD", "Root@123456"));
    }
}
