package br.voy.infrastructure.job;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.scheduling.config.ScheduledTaskHolder;

@SpringBootTest
class JobsSchedulingDisabledTest {

    @Autowired private ApplicationContext context;

    @Test
    @DisplayName("Batch jobs are not scheduled when voy.jobs.enabled is off")
    void jobsAreNotScheduledWhenFlagIsOff() {
        assertFalse(context.containsBean("jobsSchedulingConfig"));
        assertTrue(context.getBeansOfType(ScheduledAnnotationBeanPostProcessor.class).isEmpty());
        assertTrue(context.getBeansOfType(ScheduledTaskHolder.class).isEmpty());
        assertTrue(context.getBeansOfType(OpenDataSyncJob.class).size() == 1);
        assertTrue(context.getBeansOfType(CadasturSyncJob.class).size() == 1);
        assertTrue(context.getBeansOfType(EntityResolutionJob.class).size() == 1);
        assertTrue(context.getBeansOfType(LocalScoreRecomputeJob.class).size() == 1);
        assertTrue(context.getBeansOfType(GoogleRevalidationJob.class).size() == 1);
        assertTrue(context.getBeansOfType(CoverageReportJob.class).size() == 1);
        assertTrue(context.getBeansOfType(DestinationBackfillJob.class).size() == 1);
        assertTrue(context.getBeansOfType(TouristHotspotDerivationJob.class).size() == 1);
    }
}
