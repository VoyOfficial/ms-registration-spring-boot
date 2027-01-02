package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class JobCatchUpJobsOffPostgresIT {

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
        registry.add("voy.jobs.enabled", () -> "false");
        registry.add("voy.jobs.catch-up-enabled", () -> "true");
        registry.add("voy.opendata.live-enabled", () -> "false");
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("Jobs off skips catch-up even when catch-up is enabled")
    void jobsOffSkipsCatchUp() throws Exception {
        // cenary
        // action
        for (int i = 0; i < 40; i++) {
            Thread.sleep(250);
        }

        // validation
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.job_run WHERE trigger = 'CATCH_UP'",
                        Integer.class));
    }
}
