package br.voy.domain.service;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.utils.GeoCalculator;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class PublishedPlaceAddressMatcher {

    private final PlaceRepository placeRepository;
    private final OwnBasePlaceMatcher ownBasePlaceMatcher;
    private final int addressMatchMeters;
    private final int addressExactMatchMeters;

    public PublishedPlaceAddressMatcher(PlaceRepository placeRepository) {
        this(placeRepository, new OwnBasePlaceMatcher(placeRepository), 50, 150);
    }

    @Autowired
    public PublishedPlaceAddressMatcher(
            PlaceRepository placeRepository,
            OwnBasePlaceMatcher ownBasePlaceMatcher,
            @Value("${voy.places.dedup.address-match-meters:50}") int addressMatchMeters,
            @Value("${voy.places.dedup.address-exact-match-meters:150}")
                    int addressExactMatchMeters) {
        this.placeRepository = placeRepository;
        this.ownBasePlaceMatcher = ownBasePlaceMatcher;
        this.addressMatchMeters = addressMatchMeters;
        this.addressExactMatchMeters = addressExactMatchMeters;
    }

    public Optional<Place> match(Place incoming) {
        if (incoming == null || placeRepository == null) {
            return Optional.empty();
        }
        List<Place> candidates =
                placeRepository.findResolvablePlacesWithoutPhotosNear(
                        incoming.getLatitude(),
                        incoming.getLongitude(),
                        Math.max(addressMatchMeters, addressExactMatchMeters));
        if (candidates == null || candidates.isEmpty()) {
            return Optional.empty();
        }
        Place closest = null;
        double closestKm = Double.POSITIVE_INFINITY;
        for (Place candidate : candidates) {
            if (candidate.getId() == null) {
                continue;
            }
            if (incoming.getId() != null && incoming.getId().equals(candidate.getId())) {
                continue;
            }
            if (candidate.getMergedIntoId() != null) {
                continue;
            }
            if (candidate.getVisibility() != null
                    && candidate.getVisibility() != PlaceVisibility.PUBLISHED) {
                continue;
            }
            if (!AddressDedupRule.closes(
                    incoming, candidate, addressMatchMeters, addressExactMatchMeters)) {
                continue;
            }
            double kilometers =
                    GeoCalculator.haversineKm(
                            incoming.getLatitude(),
                            incoming.getLongitude(),
                            candidate.getLatitude(),
                            candidate.getLongitude(),
                            6371d);
            if (closest == null
                    || kilometers < closestKm
                    || (kilometers == closestKm
                            && candidate.getId() != null
                            && closest.getId() != null
                            && candidate.getId() < closest.getId())) {
                closest = candidate;
                closestKm = kilometers;
            }
        }
        if (closest == null) {
            return Optional.empty();
        }
        if (ownBasePlaceMatcher != null) {
            return ownBasePlaceMatcher.canonicalPublished(closest);
        }
        return Optional.of(closest);
    }
}
