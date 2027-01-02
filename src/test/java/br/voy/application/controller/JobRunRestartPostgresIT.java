package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import br.voy.MsRegistrationSpringBootApplication;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
@AutoConfigureMockMvc
class JobRunRestartPostgresIT extends NearbyV2HttpPostgresFixture {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
        registry.add("voy.jobs.enabled", () -> "false");
        registry.add("voy.jobs.catch-up-enabled", () -> "false");
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("A fresh Spring context still reads the last job_run over GET")
    void freshContextReadsLastRun() throws Exception {
        Long runId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.job_run (job_name, trigger, status, started_at, finished_at, created_count) "
                                + "VALUES ('PIPELINE', 'ADMIN', 'SUCCEEDED', NOW(), NOW(), 3) RETURNING id",
                        Long.class);
        Long adminId = insertAdmin();
        ConfigurableApplicationContext restarted =
                new SpringApplicationBuilder(MsRegistrationSpringBootApplication.class)
                        .properties(
                                "spring.datasource.url=" + NearbyV2PostgresSupport.jdbcUrl(),
                                "spring.datasource.username=" + NearbyV2PostgresSupport.username(),
                                "spring.datasource.password=" + NearbyV2PostgresSupport.password(),
                                "spring.flyway.url=" + NearbyV2PostgresSupport.jdbcUrl(),
                                "spring.flyway.user=" + NearbyV2PostgresSupport.username(),
                                "spring.flyway.password=" + NearbyV2PostgresSupport.password(),
                                "spring.flyway.enabled=true",
                                "spring.jpa.hibernate.ddl-auto=none",
                                "voy.jobs.enabled=false",
                                "voy.jobs.catch-up-enabled=false",
                                "voy.opendata.live-enabled=false",
                                "voy.security.jwt.hmac-secret=" + HMAC_SECRET,
                                "JWT_HMAC_SECRET=" + HMAC_SECRET,
                                "voy.security.pagination.secret-key=voy-pagination-secret-test-2024",
                                "server.port=0",
                                "management.server.port=0")
                        .run(
                                "--server.port=0",
                                "--management.server.port=0",
                                "--spring.datasource.url=" + NearbyV2PostgresSupport.jdbcUrl(),
                                "--spring.datasource.username="
                                        + NearbyV2PostgresSupport.username(),
                                "--spring.datasource.password="
                                        + NearbyV2PostgresSupport.password(),
                                "--spring.datasource.driver-class-name=org.postgresql.Driver",
                                "--spring.flyway.url=" + NearbyV2PostgresSupport.jdbcUrl(),
                                "--spring.flyway.user=" + NearbyV2PostgresSupport.username(),
                                "--spring.flyway.password=" + NearbyV2PostgresSupport.password(),
                                "--spring.flyway.enabled=true",
                                "--spring.jpa.hibernate.ddl-auto=none",
                                "--spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration",
                                "--voy.security.jwt.hmac-secret=" + HMAC_SECRET);
        try {
            assertEquals(
                    "SUCCEEDED",
                    restarted
                            .getBean(JdbcTemplate.class)
                            .queryForObject(
                                    "SELECT status FROM registration.job_run WHERE id = ?",
                                    String.class,
                                    runId));
            int port =
                    ((org.springframework.boot.web.servlet.context
                                            .ServletWebServerApplicationContext)
                                    restarted)
                            .getWebServer()
                            .getPort();
            org.springframework.http.ResponseEntity<String> response =
                    new org.springframework.boot.web.client.RestTemplateBuilder()
                            .build()
                            .exchange(
                                    "http://127.0.0.1:"
                                            + port
                                            + "/api/registration/v1/admin/jobs/runs/"
                                            + runId,
                                    org.springframework.http.HttpMethod.GET,
                                    new org.springframework.http.HttpEntity<>(
                                            userHeaders(jwt(adminId))),
                                    String.class);
            assertEquals(200, response.getStatusCodeValue());
            org.junit.jupiter.api.Assertions.assertTrue(
                    response.getBody() != null && response.getBody().contains("SUCCEEDED"));
            assertEquals(
                    "SUCCEEDED",
                    restarted
                            .getBean(JdbcTemplate.class)
                            .queryForObject(
                                    "SELECT status FROM registration.job_run WHERE id = ?",
                                    String.class,
                                    runId));
        } finally {
            restarted.close();
        }
    }

    private static org.springframework.http.HttpHeaders userHeaders(String token) {
        org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
        headers.add("X-User-Token", token);
        return headers;
    }
}
