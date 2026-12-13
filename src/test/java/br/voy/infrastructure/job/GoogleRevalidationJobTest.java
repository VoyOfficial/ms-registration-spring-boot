package br.voy.infrastructure.job;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.Destination;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceDetails;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.ports.DestinationQuotaPort;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.service.DestinationQuotaCalculator;
import br.voy.domain.service.GoogleRevalidationService;
import br.voy.domain.service.PlacePersistService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class GoogleRevalidationJobTest {

    @Test
    @DisplayName("The job revalidates expired rows and skips places without a destination quota")
    void runSelectsExpiredRows() {
        Map<Long, Place> places = new HashMap<>();
        places.put(
                1L,
                Place.builder()
                        .id(1L)
                        .destinationId(4L)
                        .origin(PlaceOrigin.OSM)
                        .googlePlaceId("ChIJ-expired")
                        .googleExpiresAt(LocalDateTime.now().minusDays(2))
                        .name("Expired")
                        .build());
        places.put(
                2L,
                Place.builder()
                        .id(2L)
                        .origin(PlaceOrigin.GOOGLE)
                        .googlePlaceId("ChIJ-orphan")
                        .googleExpiresAt(LocalDateTime.now().minusDays(2))
                        .name("No destination")
                        .build());
        places.put(
                3L,
                Place.builder()
                        .id(3L)
                        .destinationId(4L)
                        .googlePlaceId("ChIJ-fresh")
                        .googleExpiresAt(LocalDateTime.now().plusDays(5))
                        .name("Fresh")
                        .build());
        PlaceRepository repository = new MemoryPlaces(places);
        PlacePersistService persist = new PlacePersistService();
        org.springframework.test.util.ReflectionTestUtils.setField(
                persist, "placeRepository", repository);
        GooglePlacesPort google =
                new GooglePlacesPort() {
                    @Override
                    public br.voy.domain.entity.NearbyPlaces getNearbyPlaces(
                            br.voy.domain.entity.Coordinates coordinates,
                            Integer radius,
                            String placeType,
                            String nextPageToken) {
                        return new br.voy.domain.entity.NearbyPlaces(List.of(), null);
                    }

                    @Override
                    public PlaceDetails getPlaceDetails(String placeId) {
                        return PlaceDetails.builder().rating(4.4f).address("Rua Nova").build();
                    }

                    @Override
                    public PlaceDetails getPlaceFromText(String placeName, String city) {
                        return null;
                    }

                    @Override
                    public br.voy.domain.entity.NearbyPlaces textSearch(
                            String query,
                            br.voy.domain.entity.Coordinates coordinates,
                            Integer radiusMeters,
                            String placeType,
                            String nextPageToken) {
                        return new br.voy.domain.entity.NearbyPlaces(List.of(), null);
                    }
                };
        DestinationRepository destinations =
                new DestinationRepository() {
                    @Override
                    public List<Destination> findAll() {
                        return List.of();
                    }

                    @Override
                    public Optional<Destination> findById(Long id) {
                        return Optional.of(
                                Destination.builder().id(id).dailyGoogleCalls(150).build());
                    }

                    @Override
                    public Optional<Destination> findBySlug(String slug) {
                        return Optional.empty();
                    }

                    @Override
                    public Destination save(Destination destination) {
                        return destination;
                    }
                };
        DestinationQuotaPort quota = (destinationId, usageDate, limit) -> true;
        GoogleRevalidationService service =
                new GoogleRevalidationService(
                        google, quota, destinations, new DestinationQuotaCalculator(), persist, 30);

        int refreshed = new GoogleRevalidationJob(service, repository).run();

        assertEquals(1, refreshed);
        assertTrue(places.get(1L).getGoogleExpiresAt().isAfter(LocalDateTime.now()));
        assertEquals(PlaceOrigin.OSM, places.get(1L).getOrigin());
        assertEquals(4.4f, places.get(1L).getRating());
        assertTrue(places.get(2L).getGoogleExpiresAt().isBefore(LocalDateTime.now()));
        assertEquals("Fresh", places.get(3L).getName());
        assertNull(places.get(1L).getMergedIntoId());
    }

    private static final class MemoryPlaces implements PlaceRepository {
        private final Map<Long, Place> places;

        private MemoryPlaces(Map<Long, Place> places) {
            this.places = places;
        }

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
        public Optional<Place> findPlaceByGooglePlaceId(String googlePlaceId) {
            return places.values().stream()
                    .filter(place -> googlePlaceId.equals(place.getGooglePlaceId()))
                    .findFirst();
        }

        @Override
        public List<Place> findExpiredGooglePlaces(LocalDateTime now) {
            List<Place> expired = new ArrayList<>();
            for (Place place : places.values()) {
                if (place.getGooglePlaceId() != null
                        && (place.getGoogleExpiresAt() == null
                                || place.getGoogleExpiresAt().isBefore(now))) {
                    expired.add(place);
                }
            }
            return expired;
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
        public Optional<br.voy.domain.entity.PlacePhoto> findPlacePhotoById(Long photoId) {
            return Optional.empty();
        }

        @Override
        public Optional<List<br.voy.domain.entity.PlacePhoto>> findAllPlacePhotoById(Long placeId) {
            return Optional.empty();
        }

        @Override
        public Optional<List<Place>> findPlaceByCity(String city) {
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
        public List<Place> findResolvablePlaces() {
            return List.of();
        }
    }
}
