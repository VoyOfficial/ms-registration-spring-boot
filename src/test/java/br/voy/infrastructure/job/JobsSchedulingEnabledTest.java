package br.voy.infrastructure.job;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.config.ScheduledTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;

@SpringBootTest(properties = "voy.jobs.enabled=true")
class JobsSchedulingEnabledTest {

    @Autowired private ApplicationContext context;

    @Autowired private ScheduledTaskHolder scheduledTaskHolder;

    @Autowired private Environment environment;

    @Test
    @DisplayName("The eight batch jobs are registered when voy.jobs.enabled is on")
    void eightJobsAreRegisteredWhenFlagIsOn() {
        assertTrue(context.containsBean("jobsSchedulingConfig"));
        Set<String> scheduled =
                scheduledTaskHolder.getScheduledTasks().stream()
                        .map(ScheduledTask::toString)
                        .collect(Collectors.toSet());
        assertEquals(8, scheduledTaskHolder.getScheduledTasks().size());
        assertTrue(scheduled.stream().anyMatch(name -> name.contains("OpenDataSyncJob")));
        assertTrue(scheduled.stream().anyMatch(name -> name.contains("CadasturSyncJob")));
        assertTrue(scheduled.stream().anyMatch(name -> name.contains("EntityResolutionJob")));
        assertTrue(scheduled.stream().anyMatch(name -> name.contains("LocalScoreRecomputeJob")));
        assertTrue(scheduled.stream().anyMatch(name -> name.contains("GoogleRevalidationJob")));
        assertTrue(scheduled.stream().anyMatch(name -> name.contains("CoverageReportJob")));
        assertTrue(scheduled.stream().anyMatch(name -> name.contains("DestinationBackfillJob")));
        assertTrue(
                scheduled.stream().anyMatch(name -> name.contains("TouristHotspotDerivationJob")));
    }

    @Test
    @DisplayName("Each batch job cron is configurable through voy.jobs properties")
    void cronsAreConfigurable() {
        assertEquals("0 0 3 * * *", environment.getProperty("voy.jobs.open-data-sync.cron"));
        assertEquals("0 30 3 * * *", environment.getProperty("voy.jobs.cadastur-sync.cron"));
        assertEquals("0 0 4 * * *", environment.getProperty("voy.jobs.entity-resolution.cron"));
        assertEquals("0 30 4 * * *", environment.getProperty("voy.jobs.destination-backfill.cron"));
        assertEquals("0 45 4 * * *", environment.getProperty("voy.jobs.tourist-hotspot.cron"));
        assertEquals("0 0 5 * * *", environment.getProperty("voy.jobs.local-score.cron"));
        assertEquals("0 30 5 * * *", environment.getProperty("voy.jobs.coverage-report.cron"));
        assertEquals("0 0 2 1 * *", environment.getProperty("voy.jobs.google-revalidation.cron"));
    }
}
