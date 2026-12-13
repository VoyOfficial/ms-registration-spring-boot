package br.voy.infrastructure.job;

import br.voy.domain.entity.Place;
import br.voy.domain.service.LocalScoreCalculator;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("job")
public class LocalScoreRecomputeJob {

    private final LocalScoreCalculator localScoreCalculator;

    public LocalScoreRecomputeJob(LocalScoreCalculator localScoreCalculator) {
        this.localScoreCalculator = localScoreCalculator;
    }

    public LocalScoreCalculator.LocalScoreResult recompute(
            Place place, LocalScoreCalculator.Signals signals) {
        return localScoreCalculator.recompute(place, signals);
    }
}
