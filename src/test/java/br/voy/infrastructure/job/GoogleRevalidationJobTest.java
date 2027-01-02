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
import br.voy.domain.service.DestinationQuotaCalculator;
import br.voy.domain.service.GoogleRevalidationService;
import br.voy.domain.service.PlacePersistService;
import br.voy.testsupport.MapPlaceRepository;
import java.time.LocalDateTime;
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
        MapPlaceRepository repository = new MapPlaceRepository(places);
        PlacePersistService persist = new PlacePersistService();
        org.springframework.test.util.ReflectionTestUtils.setField(
                persist, "placeRepository", repository);
        org.springframework.test.util.ReflectionTestUtils.setField(
                persist,
                "ownBasePlaceMatcher",
                new br.voy.domain.service.OwnBasePlaceMatcher(repository));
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

                    @Override
                    public int countProvisionedSince(java.time.LocalDateTime since) {
                        return 0;
                    }
                };
        DestinationQuotaPort quota = (destinationId, usageDate, limit) -> true;
        GoogleRevalidationService service =
                new GoogleRevalidationService(
                        google,
                        quota,
                        destinations,
                        new DestinationQuotaCalculator(),
                        persist,
                        30,
                        null);

        int refreshed = new GoogleRevalidationJob(service, repository).run();

        assertEquals(1, refreshed);
        assertTrue(places.get(1L).getGoogleExpiresAt().isAfter(LocalDateTime.now()));
        assertEquals(PlaceOrigin.OSM, places.get(1L).getOrigin());
        assertEquals(4.4f, places.get(1L).getRating());
        assertTrue(places.get(2L).getGoogleExpiresAt().isBefore(LocalDateTime.now()));
        assertEquals("Fresh", places.get(3L).getName());
        assertNull(places.get(1L).getMergedIntoId());
    }
}
