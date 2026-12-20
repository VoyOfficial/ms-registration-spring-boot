package br.voy.infrastructure.job;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.ScheduledTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.scheduling.config.Task;

@SpringBootTest(properties = {"voy.jobs.enabled=true", "voy.jobs.open-data-sync.cron=0 15 1 * * *"})
class JobsSchedulingCronOverrideTest {

    @Autowired private ScheduledTaskHolder scheduledTaskHolder;

    @Test
    @DisplayName("A cron override is applied to the scheduled open-data job")
    void cronOverrideApplies() {
        boolean found = false;
        for (ScheduledTask scheduled : scheduledTaskHolder.getScheduledTasks()) {
            Task task = scheduled.getTask();
            if (task instanceof CronTask) {
                CronTask cronTask = (CronTask) task;
                if (cronTask.toString().contains("OpenDataSyncJob")
                        && "0 15 1 * * *".equals(cronTask.getExpression())) {
                    found = true;
                }
            }
        }
        assertTrue(found);
    }
}
