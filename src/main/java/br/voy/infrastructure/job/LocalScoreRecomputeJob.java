package br.voy.infrastructure.job;

import br.voy.domain.entity.Place;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.service.LocalScoreCalculator;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("job")
public class LocalScoreRecomputeJob {

    private final LocalScoreCalculator localScoreCalculator;
    private final PlaceRepository placeRepository;

    public LocalScoreRecomputeJob(
            LocalScoreCalculator localScoreCalculator, PlaceRepository placeRepository) {
        this.localScoreCalculator = localScoreCalculator;
        this.placeRepository = placeRepository;
    }

    public int run() {
        int updated = 0;
        List<Place> places = placeRepository.findResolvablePlaces();
        for (Place place : places) {
            LocalScoreCalculator.Signals signals =
                    LocalScoreCalculator.Signals.of(place.isLocal() ? "1" : "0", "0", "0", "0");
            LocalScoreCalculator.LocalScoreResult result =
                    localScoreCalculator.recompute(place, signals);
            if (!result.isPresent()) {
                continue;
            }
            placeRepository.savePlace(
                    place.toBuilder()
                            .localScore(result.getNormalized())
                            .localScoreSignals(result.getSignalsJson())
                            .localScoreUpdatedAt(LocalDateTime.now())
                            .build());
            updated++;
        }
        return updated;
    }
}
