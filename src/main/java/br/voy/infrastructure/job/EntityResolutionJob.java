package br.voy.infrastructure.job;

import br.voy.domain.service.EntityResolutionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class EntityResolutionJob {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());
    private final EntityResolutionService entityResolutionService;
    private JobScheduleRecorder jobScheduleRecorder;

    public EntityResolutionJob(EntityResolutionService entityResolutionService) {
        this.entityResolutionService = entityResolutionService;
    }

    @org.springframework.beans.factory.annotation.Autowired
    public void setJobScheduleRecorder(JobScheduleRecorder jobScheduleRecorder) {
        this.jobScheduleRecorder = jobScheduleRecorder;
    }

    public int run() {
        return entityResolutionService.resolveOutstanding();
    }

    @Scheduled(cron = "${voy.jobs.entity-resolution.cron:0 0 4 * * *}")
    public void scheduled() {
        if (jobScheduleRecorder != null) {
            jobScheduleRecorder.record(br.voy.domain.entity.JobName.ENTITY_RESOLUTION);
            return;
        }
        logger.info("ENTITY RESOLUTION JOB - applied {}", run());
    }
}
