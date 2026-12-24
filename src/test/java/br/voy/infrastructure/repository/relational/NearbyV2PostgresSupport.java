package br.voy.infrastructure.repository.relational;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.springframework.test.context.DynamicPropertyRegistry;

public final class NearbyV2PostgresSupport {

    static final String DATABASE = "voy_nearby_v2_it";

    private NearbyV2PostgresSupport() {}

    public static String username() {
        return required("IT_DATASOURCE_USERNAME");
    }

    public static String password() {
        return required("IT_DATASOURCE_PASSWORD");
    }

    public static String jdbcUrl() {
        String loginUrl = required("IT_DATASOURCE_URL");
        int slash = loginUrl.lastIndexOf('/');
        if (slash < 0 || slash == loginUrl.length() - 1) {
            throw new IllegalStateException(
                    "IT_DATASOURCE_URL must be a JDBC URL for Postgres integration tests.");
        }
        String rest = loginUrl.substring(slash + 1);
        int query = rest.indexOf('?');
        String suffix = query >= 0 ? rest.substring(query) : "";
        return loginUrl.substring(0, slash + 1) + DATABASE + suffix;
    }

    public static void register(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", NearbyV2PostgresSupport::jdbcUrl);
        registry.add("spring.datasource.username", NearbyV2PostgresSupport::username);
        registry.add("spring.datasource.password", NearbyV2PostgresSupport::password);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "2");
        registry.add("spring.datasource.hikari.minimum-idle", () -> "0");
        registry.add("spring.flyway.url", NearbyV2PostgresSupport::jdbcUrl);
        registry.add("spring.flyway.user", NearbyV2PostgresSupport::username);
        registry.add("spring.flyway.password", NearbyV2PostgresSupport::password);
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        registry.add(
                "spring.jpa.database-platform", () -> "org.hibernate.dialect.PostgreSQLDialect");
        registry.add(
                "spring.jpa.properties.hibernate.dialect",
                () -> "org.hibernate.dialect.PostgreSQLDialect");
        registry.add(
                "spring.autoconfigure.exclude",
                () ->
                        "org.springframework.boot.autoconfigure.groovy.template.GroovyTemplateAutoConfiguration");
    }

    public static void recreateAndMigrate() {
        String adminUrl = "jdbc:postgresql://127.0.0.1:5432/postgres";
        try (Connection connection = DriverManager.getConnection(adminUrl, username(), password());
                Statement statement = connection.createStatement()) {
            connection.setAutoCommit(true);
            statement.execute(
                    "SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname = '"
                            + DATABASE
                            + "' AND pid <> pg_backend_pid()");
            statement.execute("DROP DATABASE IF EXISTS " + DATABASE);
            statement.execute("CREATE DATABASE " + DATABASE);
        } catch (Exception ex) {
            throw new IllegalStateException("nearby v2 schema database", ex);
        }
        Flyway.configure()
                .dataSource(jdbcUrl(), username(), password())
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }

    public static void migrateTo(String target) {
        Flyway.configure()
                .dataSource(jdbcUrl(), username(), password())
                .locations("classpath:db/migration")
                .target(target)
                .load()
                .migrate();
    }

    public static void recreateEmpty() {
        String adminUrl = "jdbc:postgresql://127.0.0.1:5432/postgres";
        try (Connection connection = DriverManager.getConnection(adminUrl, username(), password());
                Statement statement = connection.createStatement()) {
            connection.setAutoCommit(true);
            statement.execute(
                    "SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname = '"
                            + DATABASE
                            + "' AND pid <> pg_backend_pid()");
            statement.execute("DROP DATABASE IF EXISTS " + DATABASE);
            statement.execute("CREATE DATABASE " + DATABASE);
        } catch (Exception ex) {
            throw new IllegalStateException("nearby v2 schema database", ex);
        }
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(
                    name
                            + " must be set for Postgres integration tests. "
                            + "See README.md and specs/72-login-auth/quickstart.md. "
                            + "Nearby V2 schema tests use database "
                            + DATABASE
                            + ".");
        }
        return value;
    }
}
