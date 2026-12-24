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

    public EntityResolutionJob(EntityResolutionService entityResolutionService) {
        this.entityResolutionService = entityResolutionService;
    }

    public int run() {
        return entityResolutionService.resolveOutstanding();
    }

    @Scheduled(cron = "${voy.jobs.entity-resolution.cron:0 0 4 * * *}")
    public void scheduled() {
        logger.info("ENTITY RESOLUTION JOB - applied {}", run());
    }
}
