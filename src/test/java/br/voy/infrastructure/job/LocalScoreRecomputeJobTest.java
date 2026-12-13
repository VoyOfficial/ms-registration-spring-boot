package br.voy.infrastructure.job;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.service.LocalScoreCalculator;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LocalScoreRecomputeJobTest {

    @Test
    @DisplayName("The recompute job persists a score only when a non-Google signal exists")
    void runPersistsLocalScores() {
        Map<Long, Place> places = new LinkedHashMap<>();
        places.put(
                1L,
                Place.builder()
                        .id(1L)
                        .name("Local")
                        .local(true)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .rating(4.9f)
                        .build());
        places.put(
                2L,
                Place.builder()
                        .id(2L)
                        .name("Google only")
                        .local(false)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .rating(4.9f)
                        .build());
        PlaceRepository repository =
                new PlaceRepository() {
                    @Override
                    public Place savePlace(Place placeDomain) {
                        places.put(placeDomain.getId(), placeDomain);
                        return placeDomain;
                    }

                    @Override
                    public Optional<Place> findPlaceById(Long placeId) {
                        return Optional.ofNullable(places.get(placeId));
                    }

                    @Override
                    public List<Place> findResolvablePlaces() {
                        return new ArrayList<>(places.values());
                    }

                    @Override
                    public br.voy.domain.entity.PlacePhoto savePlacePhoto(
                            Long placeId, br.voy.domain.entity.PlacePhoto placePhoto) {
                        return placePhoto;
                    }

                    @Override
                    public List<br.voy.domain.entity.PlacePhoto> saveAllPlacePhoto(
                            Long placeId, List<br.voy.domain.entity.PlacePhoto> placePhoto) {
                        return List.of();
                    }

                    @Override
                    public List<Place> findPlacesByIds(List<Long> placeIds) {
                        return List.of();
                    }

                    @Override
                    public Optional<br.voy.domain.entity.PlacePhoto> findPlacePhotoById(
                            Long photoId) {
                        return Optional.empty();
                    }

                    @Override
                    public Optional<List<br.voy.domain.entity.PlacePhoto>> findAllPlacePhotoById(
                            Long placeId) {
                        return Optional.empty();
                    }

                    @Override
                    public Optional<List<Place>> findPlaceByCity(String city) {
                        return Optional.empty();
                    }

                    @Override
                    public Optional<Place> findPlaceByGooglePlaceId(String googlePlaceId) {
                        return Optional.empty();
                    }

                    @Override
                    public List<Place> findPlacesByGooglePlaceIds(List<String> googlePlaceIds) {
                        return List.of();
                    }

                    @Override
                    public Optional<List<Place>> findPlacesWithinBoundingBox(
                            br.voy.domain.utils.BoundingBox boundingBox) {
                        return Optional.empty();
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
                    public List<Place> findPlacesWithMissingCoordinates() {
                        return List.of();
                    }

                    @Override
                    public List<Place> findByLocalScoreGreaterThan(java.math.BigDecimal minScore) {
                        return List.of();
                    }

                    @Override
                    public List<Place> findExpiredGooglePlaces(LocalDateTime now) {
                        return List.of();
                    }
                };

        int updated = new LocalScoreRecomputeJob(new LocalScoreCalculator(), repository).run();

        assertEquals(1, updated);
        assertTrue(places.get(1L).getLocalScore().doubleValue() > 0);
        assertTrue(places.get(1L).getLocalScoreSignals().contains("\"localShare\":0"));
        assertNull(places.get(2L).getLocalScore());
    }
}
