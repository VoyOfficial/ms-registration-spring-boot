package br.voy.infrastructure.job;

import br.voy.domain.entity.Destination;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceSourceLink;
import br.voy.domain.entity.TouristHotspot;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.PlaceSourceLinkRepository;
import br.voy.domain.repository.TouristHotspotRepository;
import br.voy.domain.service.LocalPlaceSignals;
import br.voy.domain.service.LocalScoreCalculator;
import br.voy.domain.service.OwnBaseProvenance;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
    private final PlaceSourceLinkRepository linkRepository;
    private final OwnBaseProvenance ownBaseProvenance;

    public LocalScoreRecomputeJob(
            LocalScoreCalculator localScoreCalculator,
            PlaceRepository placeRepository,
            TouristHotspotRepository touristHotspotRepository) {
        this(
                localScoreCalculator,
                new LocalPlaceSignals(localScoreCalculator),
                placeRepository,
                touristHotspotRepository,
                null,
                null,
                new OwnBaseProvenance());
    }

    @org.springframework.beans.factory.annotation.Autowired
    public LocalScoreRecomputeJob(
            LocalScoreCalculator localScoreCalculator,
            LocalPlaceSignals localPlaceSignals,
            PlaceRepository placeRepository,
            TouristHotspotRepository touristHotspotRepository,
            DestinationRepository destinationRepository,
            PlaceSourceLinkRepository linkRepository,
            OwnBaseProvenance ownBaseProvenance) {
        this.localScoreCalculator = localScoreCalculator;
        this.localPlaceSignals = localPlaceSignals;
        this.placeRepository = placeRepository;
        this.touristHotspotRepository = touristHotspotRepository;
        this.destinationRepository = destinationRepository;
        this.linkRepository = linkRepository;
        this.ownBaseProvenance = ownBaseProvenance;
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
        Map<Long, List<PlaceSourceLink>> links = linksByPlace(places);
        for (Place place : places) {
            boolean ownBase =
                    ownBaseProvenance.ownBase(place, links.getOrDefault(place.getId(), List.of()));
            LocalScoreCalculator.Signals signals =
                    localPlaceSignals.signals(place, hotspots, ownBase);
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

    private Map<Long, List<PlaceSourceLink>> linksByPlace(List<Place> places) {
        Map<Long, List<PlaceSourceLink>> mapped = new HashMap<>();
        if (linkRepository == null || places == null) {
            return mapped;
        }
        List<Long> ids = new ArrayList<>();
        for (Place place : places) {
            if (place.getId() != null) {
                ids.add(place.getId());
            }
        }
        if (ids.isEmpty()) {
            return mapped;
        }
        List<PlaceSourceLink> links = linkRepository.findByPlaceIds(ids);
        if (links == null) {
            return mapped;
        }
        for (PlaceSourceLink link : links) {
            if (link == null || link.getPlaceId() == null) {
                continue;
            }
            mapped.computeIfAbsent(link.getPlaceId(), key -> new ArrayList<>()).add(link);
        }
        return mapped;
    }

    @Scheduled(cron = "${voy.jobs.local-score.cron:0 0 5 * * *}")
    public void scheduled() {
        logger.info("LOCAL SCORE RECOMPUTE JOB - updated {}", run());
    }
}
