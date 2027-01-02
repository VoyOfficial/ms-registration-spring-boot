package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class JobCatchUpFreshPostgresIT {

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
        registry.add("voy.jobs.enabled", () -> "true");
        registry.add("voy.jobs.catch-up-enabled", () -> "true");
        registry.add("voy.opendata.live-enabled", () -> "false");
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
        try (Connection connection =
                        DriverManager.getConnection(
                                NearbyV2PostgresSupport.jdbcUrl(),
                                NearbyV2PostgresSupport.username(),
                                NearbyV2PostgresSupport.password());
                Statement statement = connection.createStatement()) {
            statement.execute(
                    "INSERT INTO registration.job_run (job_name, trigger, status, started_at, finished_at, created_count) "
                            + "VALUES ('PIPELINE', 'CATCH_UP', 'SUCCEEDED', NOW(), NOW(), 0)");
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("Fresh pipeline success skips catch-up")
    void freshSuccessSkipsCatchUp() throws Exception {
        for (int i = 0; i < 40; i++) {
            Thread.sleep(250);
        }
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.job_run WHERE job_name = 'PIPELINE'",
                        Integer.class));
    }
}
