package br.voy.domain.repository;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlacePhoto;
import br.voy.domain.utils.BoundingBox;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface PlaceRepository {

    Place savePlace(Place placeDomain);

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

    List<Place> findNearbyPlacesByCoordinates(
            double latitude, double longitude, int radiusInMeters);

    List<Place> findPlacesByNameContaining(String placeName);

    List<Place> findPlacesWithMissingCoordinates();

    List<Place> findByLocalScoreGreaterThan(BigDecimal minScore);

    List<Place> findResolvablePlaces();

    default List<Place> findResolvablePlacesWithoutPhotos() {
        return findResolvablePlaces();
    }

    List<Place> findExpiredGooglePlaces(LocalDateTime now);

    List<Place> findPlacesMissingDestination();
}
