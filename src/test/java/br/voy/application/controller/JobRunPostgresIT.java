package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.service.JobPipelineService;
import br.voy.infrastructure.job.OpenDataSyncJob;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class JobRunPostgresIT extends NearbyV2HttpPostgresFixture {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
        registry.add("voy.jobs.enabled", () -> "false");
        registry.add("voy.jobs.catch-up-enabled", () -> "false");
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private OpenDataSyncJob openDataSyncJob;
    @Autowired private JobPipelineService jobPipelineService;

    @Test
    @DisplayName("Admin, cron and stale lock persist job_run across reads")
    void adminCronAndStaleLockPersist() throws Exception {
        mockMvc.perform(post("/v1/admin/jobs/pipeline/run")).andExpect(status().isUnauthorized());
        Long stranger = insertUser("No Admin Job", "54000000000881", "10987654381");
        mockMvc.perform(post("/v1/admin/jobs/pipeline/run").header("X-User-Token", jwt(stranger)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/v1/admin/jobs/not-a-job/run")).andExpect(status().isUnauthorized());
        Long adminId = insertAdmin();
        mockMvc.perform(post("/v1/admin/jobs/not-a-job/run").header("X-User-Token", jwt(adminId)))
                .andExpect(status().isNotFound());
        MvcResult accepted =
                mockMvc.perform(
                                post("/v1/admin/jobs/open-data-sync/run")
                                        .header("X-User-Token", jwt(adminId)))
                        .andExpect(status().isAccepted())
                        .andReturn();
        String body = accepted.getResponse().getContentAsString();
        assertTrue(body.contains("runId"));
        waitForStatus("OPEN_DATA_SYNC", "SUCCEEDED");
        openDataSyncJob.scheduled();
        waitForStatus("OPEN_DATA_SYNC", "SUCCEEDED");
        mockMvc.perform(get("/v1/admin/jobs").header("X-User-Token", jwt(adminId)))
                .andExpect(status().isOk())
                .andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                                        "$[0].runId")
                                .isNumber())
                .andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                                        "$[0].jobName")
                                .isString())
                .andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                                        "$[0].trigger")
                                .isString())
                .andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                                        "$[0].status")
                                .isString())
                .andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                                        "$[0].startedAt")
                                .isString());
        Long runId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.job_run WHERE job_name = 'OPEN_DATA_SYNC' ORDER BY id DESC LIMIT 1",
                        Long.class);
        mockMvc.perform(get("/v1/admin/jobs/runs/" + runId).header("X-User-Token", jwt(adminId)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/v1/admin/jobs/runs/999999").header("X-User-Token", jwt(adminId)))
                .andExpect(status().isNotFound());
        jdbcTemplate.update(
                "INSERT INTO registration.job_run (job_name, trigger, status, started_at, created_count) "
                        + "VALUES ('PIPELINE', 'CATCH_UP', 'RUNNING', NOW() - INTERVAL '2 hours', 0)");
        jdbcTemplate.update(
                "INSERT INTO registration.job_lock (lock_name, locked_until, owner) VALUES ('jobs', NOW() - INTERVAL '1 hour', 'stale') "
                        + "ON CONFLICT (lock_name) DO UPDATE SET locked_until = NOW() - INTERVAL '1 hour', owner = 'stale'");
        jobPipelineService.recoverStale();
        assertEquals(
                "FAILED",
                jdbcTemplate.queryForObject(
                        "SELECT status FROM registration.job_run WHERE job_name = 'PIPELINE' AND trigger = 'CATCH_UP' ORDER BY id DESC LIMIT 1",
                        String.class));
        jdbcTemplate.update(
                "INSERT INTO registration.job_run (job_name, trigger, status, started_at, created_count) "
                        + "VALUES ('PIPELINE', 'ADMIN', 'RUNNING', NOW(), 0)");
        jdbcTemplate.update(
                "INSERT INTO registration.job_lock (lock_name, locked_until, owner) VALUES ('jobs', NOW() + INTERVAL '30 minutes', 'live') "
                        + "ON CONFLICT (lock_name) DO UPDATE SET locked_until = NOW() + INTERVAL '30 minutes', owner = 'live'");
        mockMvc.perform(post("/v1/admin/jobs/pipeline/run").header("X-User-Token", jwt(adminId)))
                .andExpect(status().isConflict());
        jdbcTemplate.update("DELETE FROM registration.job_lock");
        jdbcTemplate.update(
                "UPDATE registration.job_run SET status = 'FAILED', finished_at = NOW() WHERE status = 'RUNNING'");
        mockMvc.perform(post("/v1/admin/jobs/pipeline/run").header("X-User-Token", jwt(adminId)))
                .andExpect(status().isAccepted());
        waitForStatus("PIPELINE", "SUCCEEDED");
        assertTrue(
                jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM registration.job_run WHERE status = 'SUCCEEDED'",
                                Integer.class)
                        >= 1);
    }

    private void waitForStatus(String jobName, String status) throws InterruptedException {
        for (int i = 0; i < 40; i++) {
            Integer count =
                    jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM registration.job_run WHERE job_name = ? AND status = ?",
                            Integer.class,
                            jobName,
                            status);
            if (count != null && count > 0) {
                return;
            }
            Thread.sleep(250);
        }
        throw new AssertionError("job " + jobName + " did not reach " + status);
    }
}
