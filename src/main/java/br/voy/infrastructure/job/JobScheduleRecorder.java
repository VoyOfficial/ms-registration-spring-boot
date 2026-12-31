package br.voy.infrastructure.job;

import br.voy.domain.entity.JobName;
import br.voy.domain.entity.JobTrigger;
import br.voy.domain.service.JobPipelineService;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

@Component
public class JobScheduleRecorder {

    private final JobPipelineService jobPipelineService;

    public JobScheduleRecorder(@Lazy JobPipelineService jobPipelineService) {
        this.jobPipelineService = jobPipelineService;
    }

    public void record(JobName jobName) {
        try {
            jobPipelineService.execute(jobName, JobTrigger.SCHEDULED, false, null);
        } catch (RuntimeException ex) {
            return;
        }
    }
}
