package br.voy.domain.service;

import br.voy.domain.entity.Destination;
import br.voy.domain.entity.Place;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.repository.PlaceRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class RecommendationSeedPolicy {

    private final PlaceRepository placeRepository;
    private final DestinationRepository destinationRepository;
    private final HardExclusionPolicy hardExclusionPolicy;
    private final boolean enabled;
    private final BigDecimal minScore;
    private final int minimumSponsored;

    @Autowired
    public RecommendationSeedPolicy(
            PlaceRepository placeRepository,
            DestinationRepository destinationRepository,
            HardExclusionPolicy hardExclusionPolicy,
            @Value("${voy.places.recommendations.seed.enabled:false}") boolean enabled,
            @Value("${voy.places.recommendations.seed.min-score:0.8}") String minScore,
            @Value("${voy.places.recommendations.seed.minimum-sponsored:5}") int minimumSponsored) {
        this.placeRepository = placeRepository;
        this.destinationRepository = destinationRepository;
        this.hardExclusionPolicy = hardExclusionPolicy;
        this.enabled = enabled;
        this.minScore = new BigDecimal(minScore);
        this.minimumSponsored = minimumSponsored;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public List<Place> select(List<Place> sponsored) {
        return select(sponsored, null, null, null);
    }

    public List<Place> select(
            List<Place> sponsored, Double latitude, Double longitude, Integer radiusMeters) {
        if (!enabled || sponsored.size() >= minimumSponsored) {
            return List.of();
        }
        List<Place> seed = new ArrayList<>();
        List<Place> candidates;
        if (latitude != null && longitude != null && radiusMeters != null && radiusMeters > 0) {
            candidates =
                    placeRepository.findByLocalScoreGreaterThanNear(
                            minScore, latitude, longitude, radiusMeters);
        } else {
            candidates = placeRepository.findByLocalScoreGreaterThan(minScore);
        }
        if (candidates == null) {
            return List.of();
        }
        Set<Long> sponsoredIds = new HashSet<>();
        for (Place sponsoredPlace : sponsored) {
            if (sponsoredPlace != null && sponsoredPlace.getId() != null) {
                sponsoredIds.add(sponsoredPlace.getId());
            }
        }
        Set<Long> covered = coveredDestinationIds();
        for (Place place : candidates) {
            if (place.getId() != null && sponsoredIds.contains(place.getId())) {
                continue;
            }
            if (!place.isLocal() || place.getLocalScore() == null) {
                continue;
            }
            if (place.getLocalScore().compareTo(minScore) <= 0) {
                continue;
            }
            if (hardExclusionPolicy.isExcluded(place)
                    || place.getDestinationId() == null
                    || !covered.contains(place.getDestinationId())) {
                continue;
            }
            seed.add(place.toBuilder().recommendationType("VOY_RECOMMENDED").build());
        }
        return seed;
    }

    private Set<Long> coveredDestinationIds() {
        Set<Long> covered = new HashSet<>();
        List<Destination> destinations = destinationRepository.findAll();
        if (destinations == null) {
            return covered;
        }
        for (Destination destination : destinations) {
            if (destination != null
                    && destination.getId() != null
                    && destination.getCoverageVerifiedAt() != null) {
                covered.add(destination.getId());
            }
        }
        return covered;
    }
}
