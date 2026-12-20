package br.voy.infrastructure.job;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.TouristHotspot;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.TouristHotspotRepository;
import br.voy.domain.service.LocalScoreCalculator;
import br.voy.domain.utils.GeoCalculator;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class LocalScoreRecomputeJob {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());
    private final LocalScoreCalculator localScoreCalculator;
    private final PlaceRepository placeRepository;
    private final TouristHotspotRepository touristHotspotRepository;

    public LocalScoreRecomputeJob(
            LocalScoreCalculator localScoreCalculator,
            PlaceRepository placeRepository,
            TouristHotspotRepository touristHotspotRepository) {
        this.localScoreCalculator = localScoreCalculator;
        this.placeRepository = placeRepository;
        this.touristHotspotRepository = touristHotspotRepository;
    }

    public int run() {
        int updated = 0;
        List<TouristHotspot> hotspots = touristHotspotRepository.findAll();
        List<Place> places = placeRepository.findResolvablePlaces();
        for (Place place : places) {
            LocalScoreCalculator.Signals signals =
                    LocalScoreCalculator.Signals.of(
                            place.isLocal() ? "1" : "0", hotspotSignal(place, hotspots), "0", "0");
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

    @Scheduled(cron = "${voy.jobs.local-score.cron:0 0 5 * * *}")
    public void scheduled() {
        logger.info("LOCAL SCORE RECOMPUTE JOB - updated {}", run());
    }

    private String hotspotSignal(Place place, List<TouristHotspot> hotspots) {
        if (hotspots == null || hotspots.isEmpty()) {
            return "0";
        }
        double nearestMeters = Double.POSITIVE_INFINITY;
        for (TouristHotspot hotspot : hotspots) {
            double meters =
                    GeoCalculator.haversineKm(
                                    place.getLatitude(),
                                    place.getLongitude(),
                                    hotspot.getLatitude(),
                                    hotspot.getLongitude(),
                                    6371d)
                            * 1000d;
            if (meters < nearestMeters) {
                nearestMeters = meters;
            }
        }
        if (nearestMeters == Double.POSITIVE_INFINITY) {
            return "0";
        }
        double signal = localScoreCalculator.hotspotSignal(nearestMeters);
        if (signal < 0d) {
            signal = 0d;
        }
        if (signal > 1d) {
            signal = 1d;
        }
        return BigDecimal.valueOf(signal).setScale(3, RoundingMode.HALF_UP).toPlainString();
    }
}
