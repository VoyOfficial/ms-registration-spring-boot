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
import br.voy.testsupport.MapPlaceRepository;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TripadvisorScoreAdapterTest {

    @Test
    @DisplayName("The adapter reads a Tripadvisor rating and the fallback only displays it")
    void scoreIsDisplayedAndNotPersisted() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        java.util.concurrent.atomic.AtomicReference<String> header =
                new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicReference<String> query =
                new java.util.concurrent.atomic.AtomicReference<>();
        server.createContext(
                "/locations/dHigh",
                exchange -> {
                    header.set(exchange.getRequestHeaders().getFirst("X-API-Key"));
                    query.set(exchange.getRequestURI().getQuery());
                    byte[] body =
                            "{\"traveler_ratings\":{\"overall\":{\"rating\":4.8}}}"
                                    .getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(200, body.length);
                    exchange.getResponseBody().write(body);
                    exchange.close();
                });
        server.createContext(
                "/locations/dLow",
                exchange -> {
                    byte[] body =
                            "{\"traveler_ratings\":{\"overall\":{\"rating\":3.1}}}"
                                    .getBytes(StandardCharsets.UTF_8);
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
            assertEquals("test-key", header.get());
            assertEquals("version=1", query.get());
            assertEquals(
                    "http://example/locations/d1?version=1",
                    TripadvisorApiClient.detailsUrl("http://example", "d1"));
            org.junit.jupiter.api.Assertions.assertFalse(
                    TripadvisorApiClient.detailsUrl("http://example", "d1").contains("key="));

            AtomicReference<Place> saved = new AtomicReference<>();
            java.util.concurrent.atomic.AtomicLong ids =
                    new java.util.concurrent.atomic.AtomicLong(8);
            java.util.Map<Long, String> mappings = new java.util.HashMap<>();
            PlacePersistService persist = new PlacePersistService();
            org.springframework.test.util.ReflectionTestUtils.setField(
                    persist,
                    "placeRepository",
                    new MapPlaceRepository() {
                        @Override
                        public Place savePlace(Place placeDomain) {
                            saved.set(placeDomain);
                            long id = ids.incrementAndGet();
                            if ("high".equals(placeDomain.getName())) {
                                mappings.put(id, "dHigh");
                            } else {
                                mappings.put(id, "dLow");
                            }
                            return placeDomain.toBuilder().id(id).build();
                        }
                    });
            org.springframework.test.util.ReflectionTestUtils.setField(
                    persist,
                    "ownBasePlaceMatcher",
                    new br.voy.domain.service.OwnBasePlaceMatcher(
                            (br.voy.domain.repository.PlaceRepository)
                                    org.springframework.test.util.ReflectionTestUtils.getField(
                                            persist, "placeRepository")));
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
                            new br.voy.domain.repository.TripadvisorMappingRepository() {
                                @Override
                                public br.voy.domain.entity.TripadvisorMapping save(
                                        br.voy.domain.entity.TripadvisorMapping mapping) {
                                    return mapping;
                                }

                                @Override
                                public java.util.Optional<br.voy.domain.entity.TripadvisorMapping>
                                        findByPlaceId(Long placeId) {
                                    String locationId = mappings.get(placeId);
                                    if (locationId == null) {
                                        return java.util.Optional.empty();
                                    }
                                    return java.util.Optional.of(
                                            br.voy.domain.entity.TripadvisorMapping.builder()
                                                    .placeId(placeId)
                                                    .tripadvisorLocationId(locationId)
                                                    .origin("OSM")
                                                    .build());
                                }

                                @Override
                                public void deleteByPlaceId(Long placeId) {}
                            },
                            new br.voy.testsupport.MapPlaceRepository(),
                            new HardExclusionPolicy(),
                            new DestinationQuotaCalculator(),
                            new br.voy.domain.service.ListPhotoFillService(
                                    google,
                                    new br.voy.testsupport.MapPlaceRepository(),
                                    org.mockito.Mockito.mock(
                                            br.voy.domain.repository.DestinationRepository.class),
                                    org.mockito.Mockito.mock(
                                            br.voy.domain.service.DestinationResolver.class),
                                    quota,
                                    new DestinationQuotaCalculator(),
                                    30),
                            2000,
                            30);

            List<Place> shown =
                    new java.util.ArrayList<>(
                            fallback.supplement(
                                    Destination.builder()
                                            .id(1L)
                                            .dailyGoogleCalls(150)
                                            .coverageVerifiedAt(LocalDateTime.now())
                                            .build(),
                                    new Coordinates(-29.37, -50.87),
                                    10000,
                                    null));
            shown.sort(
                    new br.voy.domain.service.LocalRelevanceComparator()
                            .comparator(place -> 0d, place -> 0d));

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
                .latitude(-29.37)
                .longitude(-50.87)
                .build();
    }
}
