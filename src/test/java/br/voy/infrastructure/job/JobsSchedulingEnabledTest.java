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
import org.springframework.scheduling.config.ScheduledTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;

@SpringBootTest(properties = "voy.jobs.enabled=true")
class JobsSchedulingEnabledTest {

    @Autowired private ApplicationContext context;

    @Autowired private ScheduledTaskHolder scheduledTaskHolder;

    @Test
    @DisplayName("The seven batch jobs are registered when voy.jobs.enabled is on")
    void sevenJobsAreRegisteredWhenFlagIsOn() {
        assertTrue(context.containsBean("jobsSchedulingConfig"));
        Set<String> scheduled =
                scheduledTaskHolder.getScheduledTasks().stream()
                        .map(ScheduledTask::toString)
                        .collect(Collectors.toSet());
        assertEquals(7, scheduledTaskHolder.getScheduledTasks().size());
        assertTrue(scheduled.stream().anyMatch(name -> name.contains("OpenDataSyncJob")));
        assertTrue(scheduled.stream().anyMatch(name -> name.contains("CadasturSyncJob")));
        assertTrue(scheduled.stream().anyMatch(name -> name.contains("EntityResolutionJob")));
        assertTrue(scheduled.stream().anyMatch(name -> name.contains("LocalScoreRecomputeJob")));
        assertTrue(scheduled.stream().anyMatch(name -> name.contains("GoogleRevalidationJob")));
        assertTrue(scheduled.stream().anyMatch(name -> name.contains("CoverageReportJob")));
        assertTrue(scheduled.stream().anyMatch(name -> name.contains("DestinationBackfillJob")));
    }
}
