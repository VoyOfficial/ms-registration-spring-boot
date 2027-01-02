package br.voy.infrastructure.job;

import br.voy.domain.entity.JobName;
import br.voy.domain.entity.JobTrigger;
import br.voy.domain.exception.JobAlreadyRunningException;
import br.voy.domain.service.JobPipelineService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

@Component
public class JobScheduleRecorder {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());
    private final JobPipelineService jobPipelineService;

    public JobScheduleRecorder(@Lazy JobPipelineService jobPipelineService) {
        this.jobPipelineService = jobPipelineService;
    }

    public void record(JobName jobName) {
        try {
            jobPipelineService.execute(jobName, JobTrigger.SCHEDULED, false, null);
        } catch (JobAlreadyRunningException ex) {
            logger.info("JOB SCHEDULE - skipped already running {}", jobName.path());
        } catch (RuntimeException ex) {
            logger.warn("JOB SCHEDULE - failed {} {}", jobName.path(), ex.getMessage());
        }
    }
}
