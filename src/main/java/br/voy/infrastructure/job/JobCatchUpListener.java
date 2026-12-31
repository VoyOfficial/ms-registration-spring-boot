package br.voy.infrastructure.job;

import br.voy.domain.entity.JobName;
import br.voy.domain.entity.JobTrigger;
import br.voy.domain.exception.JobAlreadyRunningException;
import br.voy.domain.service.JobPipelineService;
import java.util.concurrent.Executor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "voy.jobs", name = "enabled", havingValue = "true")
public class JobCatchUpListener {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());
    private final JobPipelineService jobPipelineService;
    private final Executor taskExecutor;
    private final boolean catchUpEnabled;

    public JobCatchUpListener(
            JobPipelineService jobPipelineService,
            @Qualifier("taskExecutor") Executor taskExecutor,
            @Value("${voy.jobs.catch-up-enabled:true}") boolean catchUpEnabled) {
        this.jobPipelineService = jobPipelineService;
        this.taskExecutor = taskExecutor;
        this.catchUpEnabled = catchUpEnabled;
    }

    @Order(Ordered.LOWEST_PRECEDENCE)
    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        if (!catchUpEnabled || jobPipelineService.pipelineFresh()) {
            return;
        }
        taskExecutor.execute(
                () -> {
                    try {
                        jobPipelineService.execute(
                                JobName.PIPELINE, JobTrigger.CATCH_UP, false, null);
                    } catch (JobAlreadyRunningException ex) {
                        logger.info("JOB CATCH UP - skipped already running");
                    } catch (RuntimeException ex) {
                        logger.warn("JOB CATCH UP - failed {}", ex.getMessage());
                    }
                });
    }
}
