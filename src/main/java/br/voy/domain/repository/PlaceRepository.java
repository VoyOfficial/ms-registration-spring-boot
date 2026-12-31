package br.voy.domain.repository;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlacePhoto;
import br.voy.domain.utils.BoundingBox;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface PlaceRepository {

    Place savePlace(Place placeDomain);

    default Place savePlaceAndFlush(Place placeDomain) {
        return savePlace(placeDomain);
    }

    PlacePhoto savePlacePhoto(Long placeId, PlacePhoto placePhoto);

    List<PlacePhoto> saveAllPlacePhoto(Long placeId, List<PlacePhoto> placePhoto);

    List<Place> findPlacesByIds(List<Long> placeIds);

    Optional<Place> findPlaceById(Long placeId);

    Optional<PlacePhoto> findPlacePhotoById(Long photoId);

    Optional<List<PlacePhoto>> findAllPlacePhotoById(Long placeId);

    Optional<List<Place>> findPlaceByCity(String city);

    Optional<Place> findPlaceByGooglePlaceId(String googlePlaceId);

    List<Place> findPlacesByGooglePlaceIds(List<String> googlePlaceIds);

    Optional<List<Place>> findPlacesWithinBoundingBox(BoundingBox boundingBox);

    default List<Place> findActiveRecommendedPlacesWithinBoundingBox(
            BoundingBox boundingBox, LocalDate today) {
        return List.of();
    }

    List<Place> findNearbyPlacesByCoordinates(
            double latitude, double longitude, int radiusInMeters);

    List<Place> findPlacesByNameContaining(String placeName);

    default List<Place> findOwnBaseCandidates(double latitude, double longitude, int radiusMeters) {
        return List.of();
    }

    List<Place> findPlacesWithMissingCoordinates();

    List<Place> findByLocalScoreGreaterThan(BigDecimal minScore);

    List<Place> findByLocalScoreGreaterThanNear(
            BigDecimal minScore, double latitude, double longitude, int radiusMeters);

    List<Place> findResolvablePlaces();

    default List<Place> findResolvablePlacesWithoutPhotos() {
        return findResolvablePlaces();
    }

    default List<Place> findResolvablePlacesWithoutPhotosByDestinationId(Long destinationId) {
        List<Place> matched = new java.util.ArrayList<>();
        for (Place place : findResolvablePlacesWithoutPhotos()) {
            if (destinationId != null && destinationId.equals(place.getDestinationId())) {
                matched.add(place);
            }
        }
        return matched;
    }

    default List<Place> findResolvablePlacesWithoutPhotosMissingDestination() {
        List<Place> matched = new java.util.ArrayList<>();
        for (Place place : findResolvablePlacesWithoutPhotos()) {
            if (place.getDestinationId() == null) {
                matched.add(place);
            }
        }
        return matched;
    }

    default List<Place> findResolvablePlacesWithoutPhotosNear(
            double latitude, double longitude, int radiusMeters) {
        List<Place> matched = new java.util.ArrayList<>();
        for (Place place : findResolvablePlacesWithoutPhotos()) {
            double kilometers =
                    br.voy.domain.utils.GeoCalculator.haversineKm(
                            latitude, longitude, place.getLatitude(), place.getLongitude(), 6371d);
            if (kilometers * 1000d <= radiusMeters) {
                matched.add(place);
            }
        }
        return matched;
    }

    List<Place> findExpiredGooglePlaces(LocalDateTime now);

    List<Place> findPlacesMissingDestination();
}
