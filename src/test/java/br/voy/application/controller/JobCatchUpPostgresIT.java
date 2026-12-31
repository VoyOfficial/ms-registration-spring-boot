package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.JobName;
import br.voy.domain.entity.JobTrigger;
import br.voy.domain.service.JobPipelineService;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class JobCatchUpPostgresIT {

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
        registry.add("voy.jobs.enabled", () -> "true");
        registry.add("voy.jobs.catch-up-enabled", () -> "true");
        registry.add("voy.opendata.live-enabled", () -> "false");
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JobPipelineService jobPipelineService;

    @Test
    @DisplayName(
            "Catch-up runs pipeline when last success is missing and skips Google revalidation")
    void catchUpRunsPipelineWithoutGoogleRevalidation() throws Exception {
        waitForPipeline();
        assertTrue(
                jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM registration.job_run WHERE job_name = 'PIPELINE' AND trigger = 'CATCH_UP' AND status = 'SUCCEEDED'",
                                Integer.class)
                        >= 1);
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.job_run WHERE job_name = 'GOOGLE_REVALIDATION' AND trigger = 'CATCH_UP'",
                        Integer.class));
        jobPipelineService.execute(JobName.PIPELINE, JobTrigger.CATCH_UP, false, null);
        assertTrue(jobPipelineService.pipelineFresh());
    }

    private void waitForPipeline() throws InterruptedException {
        for (int i = 0; i < 40; i++) {
            Integer count =
                    jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM registration.job_run WHERE job_name = 'PIPELINE' AND status = 'SUCCEEDED'",
                            Integer.class);
            if (count != null && count > 0) {
                return;
            }
            Thread.sleep(250);
        }
        throw new AssertionError("catch-up pipeline did not succeed");
    }
}
