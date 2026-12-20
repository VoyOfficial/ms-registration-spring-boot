package br.voy.application.controller;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.test.context.DynamicPropertyRegistry;

/**
 * Points the acceptance tests at a real PostgreSQL database so Flyway applies the migrations.
 * Connection settings come from {@code it-datasource.properties}, whose values are {@code
 * ${ENV:default}} placeholders. Database names: {@code voy_login_it} and {@code voy_login_noadmin}.
 */
final class PostgresItSupport {

    private static final Pattern PLACEHOLDER =
            Pattern.compile("\\$\\{([A-Za-z_][A-Za-z0-9_]*)(?::([^}]*))?}");

    private static final Properties SETTINGS = load();

    private PostgresItSupport() {}

    static String mainUrl() {
        return resolve(SETTINGS.getProperty("it.datasource.url"));
    }

    static String noAdminUrl() {
        return resolve(SETTINGS.getProperty("it.datasource.no-admin-url"));
    }

    static void register(DynamicPropertyRegistry registry, String url) {
        String username = resolve(SETTINGS.getProperty("it.datasource.username"));
        String password = resolve(SETTINGS.getProperty("it.datasource.password"));
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username", () -> username);
        registry.add("spring.datasource.password", () -> password);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.flyway.url", () -> url);
        registry.add("spring.flyway.user", () -> username);
        registry.add("spring.flyway.password", () -> password);
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        registry.add(
                "spring.jpa.database-platform", () -> "org.hibernate.dialect.PostgreSQLDialect");
        registry.add(
                "spring.jpa.properties.hibernate.dialect",
                () -> "org.hibernate.dialect.PostgreSQLDialect");
    }

    private static Properties load() {
        Properties properties = new Properties();
        try (InputStream input =
                PostgresItSupport.class
                        .getClassLoader()
                        .getResourceAsStream("it-datasource.properties")) {
            if (input == null) {
                throw new IllegalStateException("it-datasource.properties is missing");
            }
            properties.load(input);
        } catch (IOException ex) {
            throw new IllegalStateException("it-datasource.properties could not be read", ex);
        }
        return properties;
    }

    static String resolve(String raw) {
        if (raw == null) {
            throw new IllegalStateException("integration-test datasource setting is missing");
        }
        Matcher matcher = PLACEHOLDER.matcher(raw);
        StringBuffer resolved = new StringBuffer();
        while (matcher.find()) {
            String fromEnv = System.getenv(matcher.group(1));
            String value = fromEnv == null || fromEnv.isBlank() ? matcher.group(2) : fromEnv;
            if (value == null) {
                value = "";
            }
            matcher.appendReplacement(resolved, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(resolved);
        return resolved.toString();
    }
}
