package br.voy.infrastructure.agents.tripadvisor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.application.controller.response.PlaceResponse;
import br.voy.domain.entity.Coordinates;
import br.voy.domain.entity.Destination;
import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.ports.DestinationQuotaPort;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.service.DestinationQuotaCalculator;
import br.voy.domain.service.GoogleFallbackService;
import br.voy.domain.service.HardExclusionPolicy;
import br.voy.domain.service.PlacePersistService;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TripadvisorScoreAdapterTest {

    @Test
    @DisplayName("The adapter reads a Tripadvisor rating and the fallback only displays it")
    void scoreIsDisplayedAndNotPersisted() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext(
                "/dHigh/details",
                exchange -> {
                    byte[] body = "{\"rating\":4.8}".getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(200, body.length);
                    exchange.getResponseBody().write(body);
                    exchange.close();
                });
        server.createContext(
                "/dLow/details",
                exchange -> {
                    byte[] body = "{\"rating\":3.1}".getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(200, body.length);
                    exchange.getResponseBody().write(body);
                    exchange.close();
                });
        server.start();
        try {
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            TripadvisorScoreAdapter adapter =
                    new TripadvisorScoreAdapter(
                            new TripadvisorApiClient(
                                    "test-key", base, java.net.http.HttpClient.newHttpClient()));
            assertEquals(4.8, adapter.scoreOnly("dHigh").orElseThrow());

            AtomicReference<Place> saved = new AtomicReference<>();
            PlacePersistService persist = new PlacePersistService();
            org.springframework.test.util.ReflectionTestUtils.setField(
                    persist,
                    "placeRepository",
                    new br.voy.domain.repository.PlaceRepository() {
                        @Override
                        public Place savePlace(Place placeDomain) {
                            saved.set(placeDomain);
                            return placeDomain.toBuilder().id(9L).build();
                        }

                        @Override
                        public Optional<Place> findPlaceById(Long placeId) {
                            return Optional.empty();
                        }

                        @Override
                        public Optional<Place> findPlaceByGooglePlaceId(String googlePlaceId) {
                            return Optional.empty();
                        }

                        @Override
                        public br.voy.domain.entity.PlacePhoto savePlacePhoto(
                                Long placeId, br.voy.domain.entity.PlacePhoto placePhoto) {
                            return placePhoto;
                        }

                        @Override
                        public java.util.List<br.voy.domain.entity.PlacePhoto> saveAllPlacePhoto(
                                Long placeId,
                                java.util.List<br.voy.domain.entity.PlacePhoto> placePhoto) {
                            return java.util.List.of();
                        }

                        @Override
                        public java.util.List<Place> findPlacesByIds(
                                java.util.List<Long> placeIds) {
                            return java.util.List.of();
                        }

                        @Override
                        public Optional<br.voy.domain.entity.PlacePhoto> findPlacePhotoById(
                                Long photoId) {
                            return Optional.empty();
                        }

                        @Override
                        public Optional<java.util.List<br.voy.domain.entity.PlacePhoto>>
                                findAllPlacePhotoById(Long placeId) {
                            return Optional.empty();
                        }

                        @Override
                        public Optional<java.util.List<Place>> findPlaceByCity(String city) {
                            return Optional.empty();
                        }

                        @Override
                        public java.util.List<Place> findPlacesByGooglePlaceIds(
                                java.util.List<String> googlePlaceIds) {
                            return java.util.List.of();
                        }

                        @Override
                        public Optional<java.util.List<Place>> findPlacesWithinBoundingBox(
                                br.voy.domain.utils.BoundingBox boundingBox) {
                            return Optional.empty();
                        }

                        @Override
                        public java.util.List<Place> findNearbyPlacesByCoordinates(
                                double latitude, double longitude, int radiusInMeters) {
                            return java.util.List.of();
                        }

                        @Override
                        public java.util.List<Place> findPlacesByNameContaining(String placeName) {
                            return java.util.List.of();
                        }

                        @Override
                        public java.util.List<Place> findPlacesWithMissingCoordinates() {
                            return java.util.List.of();
                        }

                        @Override
                        public java.util.List<Place> findByLocalScoreGreaterThan(
                                java.math.BigDecimal minScore) {
                            return java.util.List.of();
                        }

                        @Override
                        public java.util.List<Place> findResolvablePlaces() {
                            return java.util.List.of();
                        }

                        @Override
                        public java.util.List<Place> findExpiredGooglePlaces(
                                java.time.LocalDateTime now) {
                            return java.util.List.of();
                        }
                    });
            GooglePlacesPort google =
                    new GooglePlacesPort() {
                        @Override
                        public NearbyPlaces getNearbyPlaces(
                                Coordinates coordinates,
                                Integer radius,
                                String placeType,
                                String nextPageToken) {
                            return new NearbyPlaces(
                                    List.of(place("low", "dLow"), place("high", "dHigh")), null);
                        }

                        @Override
                        public br.voy.domain.entity.PlaceDetails getPlaceDetails(String placeId) {
                            return null;
                        }

                        @Override
                        public br.voy.domain.entity.PlaceDetails getPlaceFromText(
                                String placeName, String city) {
                            return null;
                        }

                        @Override
                        public NearbyPlaces textSearch(
                                String query,
                                Coordinates coordinates,
                                Integer radiusMeters,
                                String placeType,
                                String nextPageToken) {
                            return new NearbyPlaces(List.of(), null);
                        }
                    };
            DestinationQuotaPort quota = (destinationId, usageDate, limit) -> true;
            GoogleFallbackService fallback =
                    new GoogleFallbackService(
                            google,
                            adapter,
                            quota,
                            persist,
                            new HardExclusionPolicy(),
                            new DestinationQuotaCalculator(),
                            2000,
                            30);

            List<Place> shown =
                    fallback.supplement(
                            Destination.builder()
                                    .id(1L)
                                    .dailyGoogleCalls(150)
                                    .coverageVerifiedAt(LocalDateTime.now())
                                    .build(),
                            new Coordinates(-29.37, -50.87),
                            10000,
                            null);

            assertEquals("high", shown.get(0).getName());
            assertEquals(4.8, shown.get(0).getTripadvisorScore());
            assertEquals(3.1, shown.get(1).getTripadvisorScore());
            assertNull(saved.get().getTripadvisorScore());
            PlaceResponse response = PlaceResponse.fromDomain(shown.get(0));
            assertEquals(4.8, response.getTripadvisorScore());
            assertTrue(response.getTripadvisorScore() > shown.get(1).getTripadvisorScore());
        } finally {
            server.stop(0);
        }
    }

    private static Place place(String name, String locationId) {
        return Place.builder()
                .name(name)
                .googlePlaceId("g-" + name)
                .tripadvisorLocationId(locationId)
                .latitude(-29.37)
                .longitude(-50.87)
                .build();
    }
}
