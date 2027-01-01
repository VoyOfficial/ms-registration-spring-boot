package br.voy.domain.service;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceSourceLink;
import br.voy.domain.entity.TouristHotspot;
import br.voy.domain.repository.PlaceSourceLinkRepository;
import br.voy.domain.repository.TouristHotspotRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class LocalFirstRanker {

    private final VisitPlacePolicy visitPlacePolicy;
    private final OwnBaseProvenance ownBaseProvenance;
    private final LocalPlaceSignals localPlaceSignals;
    private final LocalScoreCalculator localScoreCalculator;
    private final PlaceSourceLinkRepository linkRepository;
    private final TouristHotspotRepository touristHotspotRepository;

    @Autowired
    public LocalFirstRanker(
            VisitPlacePolicy visitPlacePolicy,
            OwnBaseProvenance ownBaseProvenance,
            LocalPlaceSignals localPlaceSignals,
            LocalScoreCalculator localScoreCalculator,
            PlaceSourceLinkRepository linkRepository,
            TouristHotspotRepository touristHotspotRepository) {
        this.visitPlacePolicy = visitPlacePolicy;
        this.ownBaseProvenance = ownBaseProvenance;
        this.localPlaceSignals = localPlaceSignals;
        this.localScoreCalculator = localScoreCalculator;
        this.linkRepository = linkRepository;
        this.touristHotspotRepository = touristHotspotRepository;
    }

    public boolean isVisit(Place place, String destinationName) {
        return !visitPlacePolicy.isExcluded(place, destinationName);
    }

    public List<Place> views(List<Place> places, String destinationName, Long destinationId) {
        List<Place> ranked = new ArrayList<>();
        if (places == null || places.isEmpty()) {
            return ranked;
        }
        Map<Long, List<PlaceSourceLink>> links = linksByPlace(places);
        List<TouristHotspot> hotspots = hotspots(destinationId);
        for (Place place : places) {
            ranked.add(
                    view(
                            place,
                            destinationName,
                            links.getOrDefault(place.getId(), List.of()),
                            hotspots));
        }
        return ranked;
    }

    public List<Place> rankable(List<Place> places, String destinationName, Long destinationId) {
        List<Place> kept = new ArrayList<>();
        for (Place place : views(places, destinationName, destinationId)) {
            if (isVisit(place, destinationName)) {
                kept.add(place);
            }
        }
        return kept;
    }

    public Place view(Place place, String destinationName, Long destinationId) {
        if (place == null) {
            return null;
        }
        List<Place> ranked = views(List.of(place), destinationName, destinationId);
        return ranked.isEmpty() ? place : ranked.get(0);
    }

    public Place view(
            Place place,
            String destinationName,
            List<PlaceSourceLink> links,
            List<TouristHotspot> hotspots) {
        if (place == null || !isVisit(place, destinationName)) {
            return place;
        }
        boolean ownBase = ownBaseProvenance.ownBase(place, links);
        boolean chain = localPlaceSignals.chain(place);
        boolean observation = localPlaceSignals.inObservation(place, hotspots);
        BigDecimal score = place.getLocalScore();
        String signalsJson = place.getLocalScoreSignals();
        if (!ownBase && !place.isLocal()) {
            score = null;
        } else if (score == null) {
            LocalScoreCalculator.LocalScoreResult result =
                    localScoreCalculator.calculate(
                            localPlaceSignals.signals(place, hotspots, ownBase));
            if (result.isPresent()) {
                score = result.getNormalized();
                signalsJson = result.getSignalsJson();
            }
        }
        return place.toBuilder()
                .ownBase(ownBase)
                .chain(chain)
                .inObservation(observation)
                .localScore(score)
                .localScoreSignals(signalsJson)
                .build();
    }

    private Map<Long, List<PlaceSourceLink>> linksByPlace(List<Place> places) {
        List<Long> ids = new ArrayList<>();
        for (Place place : places) {
            if (place != null && place.getId() != null) {
                ids.add(place.getId());
            }
        }
        Map<Long, List<PlaceSourceLink>> mapped = new HashMap<>();
        if (ids.isEmpty() || linkRepository == null) {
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

    private List<TouristHotspot> hotspots(Long destinationId) {
        if (touristHotspotRepository == null) {
            return List.of();
        }
        if (destinationId == null) {
            return touristHotspotRepository.findAll();
        }
        return touristHotspotRepository.findByDestinationId(destinationId);
    }
}
