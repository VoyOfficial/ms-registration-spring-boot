package br.voy.testsupport;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlacePhoto;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.utils.BoundingBox;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class MapPlaceRepository implements PlaceRepository {

    public final Map<Long, Place> places;

    public MapPlaceRepository() {
        this(new LinkedHashMap<>());
    }

    public MapPlaceRepository(Map<Long, Place> places) {
        this.places = places;
    }

    @Override
    public Place savePlace(Place placeDomain) {
        places.put(placeDomain.getId(), placeDomain);
        return placeDomain;
    }

    @Override
    public PlacePhoto savePlacePhoto(Long placeId, PlacePhoto placePhoto) {
        return placePhoto;
    }

    @Override
    public List<PlacePhoto> saveAllPlacePhoto(Long placeId, List<PlacePhoto> placePhoto) {
        return placePhoto == null ? List.of() : placePhoto;
    }

    @Override
    public List<Place> findPlacesByIds(List<Long> placeIds) {
        List<Place> found = new ArrayList<>();
        if (placeIds == null) {
            return found;
        }
        for (Long id : placeIds) {
            Place place = places.get(id);
            if (place != null) {
                found.add(place);
            }
        }
        return found;
    }

    @Override
    public Optional<Place> findPlaceById(Long placeId) {
        return Optional.ofNullable(places.get(placeId));
    }

    @Override
    public Optional<PlacePhoto> findPlacePhotoById(Long photoId) {
        return Optional.empty();
    }

    @Override
    public Optional<List<PlacePhoto>> findAllPlacePhotoById(Long placeId) {
        return Optional.empty();
    }

    @Override
    public Optional<List<Place>> findPlaceByCity(String city) {
        return Optional.empty();
    }

    @Override
    public Optional<Place> findPlaceByGooglePlaceId(String googlePlaceId) {
        if (googlePlaceId == null) {
            return Optional.empty();
        }
        return places.values().stream()
                .filter(place -> googlePlaceId.equals(place.getGooglePlaceId()))
                .findFirst();
    }

    @Override
    public List<Place> findPlacesByGooglePlaceIds(List<String> googlePlaceIds) {
        return List.of();
    }

    @Override
    public Optional<List<Place>> findPlacesWithinBoundingBox(BoundingBox boundingBox) {
        return Optional.empty();
    }

    @Override
    public List<Place> findActiveRecommendedPlacesWithinBoundingBox(
            BoundingBox boundingBox, LocalDate today) {
        if (boundingBox == null || today == null) {
            return List.of();
        }
        List<Place> matched = new ArrayList<>();
        for (Place place : places.values()) {
            if (place.getMergedIntoId() != null) {
                continue;
            }
            if (place.getVisibility() != null
                    && place.getVisibility() != PlaceVisibility.PUBLISHED) {
                continue;
            }
            if (place.isPermanentlyClosed()) {
                continue;
            }
            if (!place.isStatus() || place.getEndRecommendation() == null) {
                continue;
            }
            if (place.getEndRecommendation().isBefore(today)) {
                continue;
            }
            if (place.getStartRecommendation() != null
                    && place.getStartRecommendation().isAfter(today)) {
                continue;
            }
            if (place.getLatitude() < boundingBox.getMinLat()
                    || place.getLatitude() > boundingBox.getMaxLat()
                    || place.getLongitude() < boundingBox.getMinLon()
                    || place.getLongitude() > boundingBox.getMaxLon()) {
                continue;
            }
            matched.add(place);
        }
        return matched;
    }

    @Override
    public List<Place> findNearbyPlacesByCoordinates(
            double latitude, double longitude, int radiusInMeters) {
        return List.of();
    }

    @Override
    public List<Place> findPlacesByNameContaining(String placeName) {
        return List.of();
    }

    @Override
    public List<Place> findOwnBaseCandidates(double latitude, double longitude, int radiusMeters) {
        var box =
                br.voy.domain.utils.GeoCalculator.boundingBox(
                        latitude, longitude, radiusMeters / 1000d, 6371d);
        List<Place> matched = new ArrayList<>();
        for (Place place : places.values()) {
            if (place.getMergedIntoId() != null) {
                continue;
            }
            if (place.getVisibility() != null
                    && place.getVisibility() != PlaceVisibility.PUBLISHED) {
                continue;
            }
            if (place.getOrigin() == br.voy.domain.entity.PlaceOrigin.GOOGLE) {
                continue;
            }
            if (place.getLatitude() < box.getMinLat()
                    || place.getLatitude() > box.getMaxLat()
                    || place.getLongitude() < box.getMinLon()
                    || place.getLongitude() > box.getMaxLon()) {
                continue;
            }
            matched.add(place);
        }
        return matched;
    }

    @Override
    public List<Place> findPlacesWithMissingCoordinates() {
        return List.of();
    }

    @Override
    public List<Place> findByLocalScoreGreaterThan(BigDecimal minScore) {
        return List.of();
    }

    @Override
    public List<Place> findByLocalScoreGreaterThanNear(
            BigDecimal minScore, double latitude, double longitude, int radiusMeters) {
        return List.of();
    }

    @Override
    public List<Place> findResolvablePlaces() {
        List<Place> resolvable = new ArrayList<>();
        for (Place place : places.values()) {
            if (place.getMergedIntoId() == null
                    && place.getVisibility() != PlaceVisibility.PENDING_REVIEW) {
                resolvable.add(place);
            }
        }
        return resolvable;
    }

    @Override
    public List<Place> findPlacesMissingDestination() {
        List<Place> missing = new ArrayList<>();
        for (Place place : places.values()) {
            if (place.getDestinationId() == null) {
                missing.add(place);
            }
        }
        return missing;
    }

    @Override
    public List<Place> findExpiredGooglePlaces(LocalDateTime now) {
        List<Place> expired = new ArrayList<>();
        for (Place place : places.values()) {
            if (place.getGooglePlaceId() != null
                    && place.getMergedIntoId() == null
                    && (place.getVisibility() == null
                            || place.getVisibility()
                                    == br.voy.domain.entity.PlaceVisibility.PUBLISHED)
                    && (place.getGoogleExpiresAt() == null
                            || place.getGoogleExpiresAt().isBefore(now))) {
                expired.add(place);
            }
        }
        return expired;
    }
}
