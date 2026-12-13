package br.voy.infrastructure.job;

import br.voy.domain.entity.DedupBand;
import br.voy.domain.service.EntityResolutionService;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("job")
public class EntityResolutionJob {

    private final EntityResolutionService entityResolutionService;

    public EntityResolutionJob(EntityResolutionService entityResolutionService) {
        this.entityResolutionService = entityResolutionService;
    }

    public DedupBand decide(double score) {
        return entityResolutionService.decide(score);
    }
}
