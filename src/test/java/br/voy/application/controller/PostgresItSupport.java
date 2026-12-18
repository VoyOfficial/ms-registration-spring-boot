package br.voy.application.controller;

import org.springframework.test.context.DynamicPropertyRegistry;

/**
 * Points the acceptance tests at a real PostgreSQL database so Flyway applies the migrations. This
 * environment has no Docker socket, so the databases are the local PostgreSQL 16 cluster ({@code
 * voy_login_it} and {@code voy_login_noadmin}) instead of a Testcontainers instance.
 */
final class PostgresItSupport {

    static final String USER = "voy";

    static final String PASSWORD = "password";

    static final String MAIN_URL = "jdbc:postgresql://127.0.0.1:5432/voy_login_it";

    static final String NO_ADMIN_URL = "jdbc:postgresql://127.0.0.1:5432/voy_login_noadmin";

    private PostgresItSupport() {}

    static void register(DynamicPropertyRegistry registry, String url) {
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username", () -> USER);
        registry.add("spring.datasource.password", () -> PASSWORD);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.flyway.url", () -> url);
        registry.add("spring.flyway.user", () -> USER);
        registry.add("spring.flyway.password", () -> PASSWORD);
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        registry.add(
                "spring.jpa.database-platform", () -> "org.hibernate.dialect.PostgreSQLDialect");
        registry.add(
                "spring.jpa.properties.hibernate.dialect",
                () -> "org.hibernate.dialect.PostgreSQLDialect");
    }
}
