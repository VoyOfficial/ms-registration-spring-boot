package br.voy.infrastructure.job;

import br.voy.domain.service.JobPipelineService;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
public class JobStartupRecovery {

    private final JobPipelineService jobPipelineService;

    public JobStartupRecovery(JobPipelineService jobPipelineService) {
        this.jobPipelineService = jobPipelineService;
    }

    @Order(Ordered.HIGHEST_PRECEDENCE)
    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        jobPipelineService.recoverOrphans();
    }
}
