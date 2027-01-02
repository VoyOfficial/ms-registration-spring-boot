package br.voy.infrastructure.job;

import br.voy.domain.entity.Destination;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.TouristHotspot;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.TouristHotspotRepository;
import br.voy.domain.service.LocalPlaceSignals;
import br.voy.domain.service.LocalScoreCalculator;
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
    private final LocalPlaceSignals localPlaceSignals;
    private final PlaceRepository placeRepository;
    private final TouristHotspotRepository touristHotspotRepository;
    private final DestinationRepository destinationRepository;

    public LocalScoreRecomputeJob(
            LocalScoreCalculator localScoreCalculator,
            PlaceRepository placeRepository,
            TouristHotspotRepository touristHotspotRepository) {
        this(
                localScoreCalculator,
                new LocalPlaceSignals(localScoreCalculator),
                placeRepository,
                touristHotspotRepository,
                null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public LocalScoreRecomputeJob(
            LocalScoreCalculator localScoreCalculator,
            LocalPlaceSignals localPlaceSignals,
            PlaceRepository placeRepository,
            TouristHotspotRepository touristHotspotRepository,
            DestinationRepository destinationRepository) {
        this.localScoreCalculator = localScoreCalculator;
        this.localPlaceSignals = localPlaceSignals;
        this.placeRepository = placeRepository;
        this.touristHotspotRepository = touristHotspotRepository;
        this.destinationRepository = destinationRepository;
    }

    public int run() {
        int updated = 0;
        if (destinationRepository == null) {
            return recompute(
                    placeRepository.findResolvablePlacesWithoutPhotos(),
                    touristHotspotRepository.findAll());
        }
        for (Destination destination : destinationRepository.findAll()) {
            updated +=
                    recompute(
                            placeRepository.findResolvablePlacesWithoutPhotosByDestinationId(
                                    destination.getId()),
                            touristHotspotRepository.findByDestinationId(destination.getId()));
        }
        updated +=
                recompute(
                        placeRepository.findResolvablePlacesWithoutPhotosMissingDestination(),
                        List.of());
        return updated;
    }

    private int recompute(List<Place> places, List<TouristHotspot> hotspots) {
        int updated = 0;
        for (Place place : places) {
            LocalScoreCalculator.Signals signals = localPlaceSignals.signals(place, hotspots);
            LocalScoreCalculator.LocalScoreResult result = localScoreCalculator.calculate(signals);
            boolean observation = localPlaceSignals.inObservation(place, hotspots);
            if (!result.isPresent()
                    && place.getLocalScore() == null
                    && observation == place.isInObservation()) {
                continue;
            }
            placeRepository.savePlace(
                    place.toBuilder()
                            .inObservation(observation)
                            .localScore(result.isPresent() ? result.getNormalized() : null)
                            .localScoreSignals(result.isPresent() ? result.getSignalsJson() : null)
                            .localScoreUpdatedAt(result.isPresent() ? LocalDateTime.now() : null)
                            .build());
            updated++;
        }
        return updated;
    }

    private JobScheduleRecorder jobScheduleRecorder;

    @org.springframework.beans.factory.annotation.Autowired
    public void setJobScheduleRecorder(JobScheduleRecorder jobScheduleRecorder) {
        this.jobScheduleRecorder = jobScheduleRecorder;
    }

    @Scheduled(cron = "${voy.jobs.local-score.cron:0 0 5 * * *}")
    public void scheduled() {
        if (jobScheduleRecorder != null) {
            jobScheduleRecorder.record(br.voy.domain.entity.JobName.LOCAL_SCORE);
            return;
        }
        logger.info("LOCAL SCORE RECOMPUTE JOB - updated {}", run());
    }
}
