package br.voy.infrastructure.job;

import br.voy.domain.entity.JobName;
import br.voy.domain.entity.JobTrigger;
import br.voy.domain.service.JobPipelineService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "voy.jobs", name = "enabled", havingValue = "true")
public class JobCatchUpListener {

    private final JobPipelineService jobPipelineService;
    private final boolean catchUpEnabled;

    public JobCatchUpListener(
            JobPipelineService jobPipelineService,
            @Value("${voy.jobs.catch-up-enabled:true}") boolean catchUpEnabled) {
        this.jobPipelineService = jobPipelineService;
        this.catchUpEnabled = catchUpEnabled;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        jobPipelineService.recoverStale();
        if (!catchUpEnabled || jobPipelineService.pipelineFresh()) {
            return;
        }
        Thread thread =
                new Thread(
                        () ->
                                jobPipelineService.execute(
                                        JobName.PIPELINE, JobTrigger.CATCH_UP, false, null),
                        "job-catch-up");
        thread.setDaemon(true);
        thread.start();
    }
}
