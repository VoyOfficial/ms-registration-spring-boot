package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.Coordinates;
import br.voy.domain.entity.Destination;
import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlacePhoto;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.service.DestinationQuotaCalculator;
import br.voy.domain.service.GoogleFallbackService;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class NearbyV2FallbackHttpPostgresTest extends NearbyV2HttpPostgresFixture {

    @Autowired private GoogleFallbackService googleFallbackService;
    @Autowired private DestinationRepository destinationRepository;
    @Autowired private DestinationQuotaCalculator quotaCalculator;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Test
    @DisplayName("An exhausted destination makes no Google call")
    void exhaustedDestinationSkipsGoogle() throws Exception {
        stampCoverage();
        insertPlace("Local Exhausted", -29.401, -50.901, true, false, 0.7);
        Destination destination = destination();
        int limit = quotaCalculator.effectiveDailyLimit(destination, LocalDate.now());
        setUsage(destination.getId(), limit);
        stubGooglePlace("Should Not Persist", "ChIJ-exhausted", -29.401, -50.901);

        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.401")
                                .param("longitude", "-50.901")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(org.hamcrest.Matchers.hasItem("Local Exhausted")));
        verify(googlePlacesPort, never())
                .getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any());
        assertEquals(limit, usage(destination.getId()));
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = 'ChIJ-exhausted'",
                        Integer.class));
    }

    @Test
    @DisplayName("A successful fallback increments google_call_usage")
    void successfulFallbackIncrementsUsage() throws Exception {
        stampCoverage();
        insertPlace("Local Increment", -29.411, -50.911, true, false, 0.7);
        Destination destination = destination();
        clearUsage(destination.getId());
        stubGooglePlace("Google Increment", "ChIJ-increment", -29.411, -50.911);

        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.411")
                                .param("longitude", "-50.911")
                                .param("radius", "800"))
                .andExpect(status().isOk());
        assertEquals(1, usage(destination.getId()));
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = 'ChIJ-increment'",
                        Integer.class));
    }

    @Test
    @DisplayName("Two concurrent supplements with one call left make exactly one Google call")
    void concurrentSupplementUsesOneRemainingCall() throws Exception {
        stampCoverage();
        Destination destination = destination();
        int limit = quotaCalculator.effectiveDailyLimit(destination, LocalDate.now());
        setUsage(destination.getId(), limit - 1);
        AtomicInteger googleCalls = new AtomicInteger();
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenAnswer(
                        invocation -> {
                            googleCalls.incrementAndGet();
                            return new NearbyPlaces(
                                    List.of(
                                            Place.builder()
                                                    .name("Race Place")
                                                    .googlePlaceId("ChIJ-race-" + googleCalls.get())
                                                    .latitude(-29.421)
                                                    .longitude(-50.921)
                                                    .visibility(PlaceVisibility.PUBLISHED)
                                                    .googleTypes("cafe")
                                                    .category("cafe")
                                                    .build()),
                                    null);
                        });
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> first =
                    pool.submit(
                            () -> {
                                await(start);
                                googleFallbackService.supplement(
                                        destination, new Coordinates(-29.421, -50.921), 800, null);
                            });
            Future<?> second =
                    pool.submit(
                            () -> {
                                await(start);
                                googleFallbackService.supplement(
                                        destination, new Coordinates(-29.421, -50.921), 800, null);
                            });
            start.countDown();
            first.get();
            second.get();
        } finally {
            pool.shutdownNow();
        }
        assertEquals(1, googleCalls.get());
        assertEquals(limit, usage(destination.getId()));
    }

    @Test
    @DisplayName("A last-resort row stores its list photo after the search returns")
    void lastResortPhotoIsStoredAfterSearch() throws Exception {
        stampCoverage();
        clearUsage(destination().getId());
        insertPlace("Local Photo", -29.431, -50.931, true, false, 0.7);
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .name("Photo Fallback")
                                                .googlePlaceId("ChIJ-photo-fallback")
                                                .principalPhoto("fallback-ref")
                                                .latitude(-29.431)
                                                .longitude(-50.931)
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .googleTypes("cafe")
                                                .category("cafe")
                                                .build()),
                                null));
        when(googlePlacesPort.fetchListPhoto("fallback-ref"))
                .thenReturn(
                        PlacePhoto.builder()
                                .photoReference("fallback-ref")
                                .imageBase64("cGhvdG8=")
                                .build());

        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.431")
                                .param("longitude", "-50.931")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(org.hamcrest.Matchers.hasItem("Photo Fallback")))
                .andExpect(
                        jsonPath("$.places[?(@.name=='Photo Fallback')].photo")
                                .value(org.hamcrest.Matchers.hasItem("cGhvdG8=")));
        assertTrue(waitForPhoto("ChIJ-photo-fallback"));
    }

    @Test
    @DisplayName("First-page photo budget is spent only on last-resort rows that land on the page")
    void firstPagePhotoBudgetFollowsPageOrder() throws Exception {
        stampCoverage();
        clearUsage(destination().getId());
        for (int i = 0; i < 19; i++) {
            insertPlace("Local Page " + i, -29.480 + (i * 0.0001), -50.980, true, false, 0.9);
        }
        List<Place> google = new java.util.ArrayList<>();
        for (int i = 0; i < 4; i++) {
            google.add(
                    Place.builder()
                            .name("Far Fallback " + i)
                            .googlePlaceId("ChIJ-far-photo-" + i)
                            .principalPhoto("far-ref-" + i)
                            .latitude(-29.484)
                            .longitude(-50.984)
                            .visibility(PlaceVisibility.PUBLISHED)
                            .googleTypes("cafe")
                            .category("cafe")
                            .build());
        }
        google.add(
                Place.builder()
                        .name("Near Fallback")
                        .googlePlaceId("ChIJ-near-photo")
                        .principalPhoto("near-ref")
                        .latitude(-29.480)
                        .longitude(-50.980)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .googleTypes("cafe")
                        .category("cafe")
                        .build());
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(google, null));
        when(googlePlacesPort.fetchListPhoto(org.mockito.ArgumentMatchers.startsWith("far-ref-")))
                .thenAnswer(
                        invocation -> {
                            Thread.sleep(1500);
                            return PlacePhoto.builder()
                                    .photoReference(invocation.getArgument(0))
                                    .imageBase64("ZmFy")
                                    .build();
                        });
        when(googlePlacesPort.fetchListPhoto("near-ref"))
                .thenReturn(
                        PlacePhoto.builder()
                                .photoReference("near-ref")
                                .imageBase64("bmVhcg==")
                                .build());

        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.480")
                                .param("longitude", "-50.980")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[?(@.name=='Near Fallback')].photo")
                                .value(org.hamcrest.Matchers.hasItem("bmVhcg==")));
        verify(googlePlacesPort, never())
                .fetchListPhoto(org.mockito.ArgumentMatchers.startsWith("far-ref-"));
    }

    @Test
    @DisplayName("Page-two last-resort photos are fetched only after that page is requested")
    void secondPageFetchesOnlyItsLastResortPhotos() throws Exception {
        stampCoverage();
        clearUsage(destination().getId());
        List<Place> google = new java.util.ArrayList<>();
        for (int i = 0; i < 21; i++) {
            google.add(
                    Place.builder()
                            .name("Paged Fallback " + i)
                            .googlePlaceId("ChIJ-page-photo-" + i)
                            .principalPhoto("page-ref-" + i)
                            .latitude(-29.490 - (i * 0.0001))
                            .longitude(-50.990)
                            .visibility(PlaceVisibility.PUBLISHED)
                            .googleTypes("cafe")
                            .category("cafe")
                            .build());
        }
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(google, null));
        when(googlePlacesPort.fetchListPhoto(org.mockito.ArgumentMatchers.startsWith("page-ref-")))
                .thenAnswer(
                        invocation ->
                                PlacePhoto.builder()
                                        .photoReference(invocation.getArgument(0))
                                        .imageBase64("cGFnZQ==")
                                        .build());

        MvcResult first =
                mockMvc.perform(
                                get("/v1/places/discover")
                                        .param("latitude", "-29.490")
                                        .param("longitude", "-50.990")
                                        .param("radius", "1500"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.places.length()").value(20))
                        .andReturn();
        verify(googlePlacesPort, never()).fetchListPhoto("page-ref-20");
        String token =
                new com.fasterxml.jackson.databind.ObjectMapper()
                        .readTree(first.getResponse().getContentAsString())
                        .path("nextPageToken")
                        .asText();
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.490")
                                .param("longitude", "-50.990")
                                .param("radius", "1500")
                                .param("nextPageToken", token))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[?(@.name=='Paged Fallback 20')].photo")
                                .value(org.hamcrest.Matchers.hasItem("cGFnZQ==")));
        verify(googlePlacesPort).fetchListPhoto("page-ref-20");
    }

    @Test
    @DisplayName("A failed list photo fetch does not fail discover")
    void failedPhotoFetchKeepsDiscoverOk() throws Exception {
        stampCoverage();
        clearUsage(destination().getId());
        insertPlace("Local Photo Fail", -29.441, -50.941, true, false, 0.7);
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .name("Photo Fail Fallback")
                                                .googlePlaceId("ChIJ-photo-fail")
                                                .principalPhoto("fail-ref")
                                                .latitude(-29.441)
                                                .longitude(-50.941)
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .googleTypes("cafe")
                                                .category("cafe")
                                                .build()),
                                null));
        when(googlePlacesPort.fetchListPhoto("fail-ref"))
                .thenThrow(new IllegalStateException("photo down"));

        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.441")
                                .param("longitude", "-50.941")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(org.hamcrest.Matchers.hasItem("Photo Fail Fallback")));
    }

    @Test
    @DisplayName("A typed fallback does not persist an off-type Google row")
    void typedFallbackDoesNotPersistOffType() throws Exception {
        stampCoverage();
        clearUsage(destination().getId());
        insertPlace("Local Restaurant", -29.451, -50.951, true, false, 0.8);
        jdbcTemplate.update(
                "UPDATE registration.place SET category = 'restaurant', google_types = 'restaurant' WHERE name = 'Local Restaurant'");
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .name("Off Type Cafe Persist")
                                                .googlePlaceId("ChIJ-off-type-persist")
                                                .googleTypes("cafe")
                                                .latitude(-29.451)
                                                .longitude(-50.951)
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .build()),
                                null));

        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.451")
                                .param("longitude", "-50.951")
                                .param("radius", "800")
                                .param("placeType", "restaurant"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(
                                        org.hamcrest.Matchers.not(
                                                org.hamcrest.Matchers.hasItem(
                                                        "Off Type Cafe Persist"))));
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = 'ChIJ-off-type-persist'",
                        Integer.class));
    }

    @Test
    @DisplayName("A Google timeout still consumes the reserved quota")
    void timeoutKeepsQuotaConsumed() throws Exception {
        stampCoverage();
        Destination destination = destination();
        clearUsage(destination.getId());
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenAnswer(
                        invocation -> {
                            Thread.sleep(6000);
                            return new NearbyPlaces(List.of(), null);
                        });

        googleFallbackService.supplement(destination, new Coordinates(-29.461, -50.961), 800, null);

        assertEquals(1, usage(destination.getId()));
    }

    @Test
    @DisplayName(
            "A closed fallback hit closes a matching open row and does not create a new closed row")
    void closedFallbackClosesExistingOpenRowOnly() throws Exception {
        stampCoverage();
        clearUsage(destination().getId());
        insertPlace("Local Closed Match", -29.491, -50.991, true, false, 0.7);
        Long openId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, google_place_id, origin, visibility, permanently_closed, destination_id) "
                                + "VALUES ('Open Match', 'Rua', -29.491, -50.991, 'ChIJ-open-match', 'GOOGLE', 'PUBLISHED', FALSE, "
                                + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela')) RETURNING id",
                        Long.class);
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .name("Open Match")
                                                .googlePlaceId("ChIJ-open-match")
                                                .permanentlyClosed(true)
                                                .latitude(-29.491)
                                                .longitude(-50.991)
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .googleTypes("cafe")
                                                .category("cafe")
                                                .build(),
                                        Place.builder()
                                                .name("Brand New Closed")
                                                .googlePlaceId("ChIJ-new-closed")
                                                .permanentlyClosed(true)
                                                .latitude(-29.491)
                                                .longitude(-50.991)
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .googleTypes("cafe")
                                                .category("cafe")
                                                .build()),
                                null));

        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.491")
                                .param("longitude", "-50.991")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(
                                        org.hamcrest.Matchers.not(
                                                org.hamcrest.Matchers.hasItem("Open Match"))))
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(
                                        org.hamcrest.Matchers.not(
                                                org.hamcrest.Matchers.hasItem(
                                                        "Brand New Closed"))));
        assertEquals(
                Boolean.TRUE,
                jdbcTemplate.queryForObject(
                        "SELECT permanently_closed FROM registration.place WHERE id = ?",
                        Boolean.class,
                        openId));
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = 'ChIJ-new-closed'",
                        Integer.class));
    }

    @Test
    @DisplayName("A closed fallback hit closes a matching own-base row by name and coordinates")
    void closedFallbackClosesOwnBaseNameMatch() throws Exception {
        stampCoverage();
        clearUsage(destination().getId());
        insertPlace("Local Closed Match Own", -29.492, -50.992, true, false, 0.7);
        Long osmId = insertPlace("Osm Closed Match", -29.492, -50.992, true, false, 0.7);
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .name("Osm Closed Match")
                                                .googlePlaceId("ChIJ-osm-closed-match")
                                                .permanentlyClosed(true)
                                                .latitude(-29.492)
                                                .longitude(-50.992)
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .googleTypes("cafe")
                                                .category("cafe")
                                                .build()),
                                null));

        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.492")
                                .param("longitude", "-50.992")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(
                                        org.hamcrest.Matchers.not(
                                                org.hamcrest.Matchers.hasItem(
                                                        "Osm Closed Match"))));
        assertEquals(
                Boolean.TRUE,
                jdbcTemplate.queryForObject(
                        "SELECT permanently_closed FROM registration.place WHERE id = ?",
                        Boolean.class,
                        osmId));
        assertEquals(
                osmId,
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.place WHERE google_place_id = 'ChIJ-osm-closed-match'",
                        Long.class));
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE name = 'Osm Closed Match'",
                        Integer.class));
    }

    @Test
    @DisplayName("A closed fallback hit closes only the closest same-name own-base row")
    void closedFallbackClosesClosestSameNameRow() throws Exception {
        stampCoverage();
        clearUsage(destination().getId());
        insertPlace("Local Closest", -29.500, -51.000, true, false, 0.7);
        Long closer = insertPlace("Twin Cafe", -29.5000, -51.0000, false, false, 0.4);
        Long farther = insertPlace("Twin Cafe", -29.50036, -51.0000, false, false, 0.4);
        stubClosedHit("Twin Cafe", "ChIJ-twin-cafe", -29.5000, -51.0000);

        discoverAt(-29.500, -51.000);

        assertClosed(closer, true);
        assertClosed(farther, false);
    }

    @Test
    @DisplayName("A closed fallback hit leaves an own-base row linked to another Google id open")
    void closedFallbackKeepsDifferentGoogleId() throws Exception {
        stampCoverage();
        clearUsage(destination().getId());
        insertPlace("Local Other Google", -29.501, -51.001, true, false, 0.7);
        Long osmId = insertPlace("Linked Cafe", -29.501, -51.001, false, false, 0.4);
        jdbcTemplate.update(
                "UPDATE registration.place SET google_place_id = 'ChIJ-already-linked' WHERE id = ?",
                osmId);
        stubClosedHit("Linked Cafe", "ChIJ-new-closed-link", -29.501, -51.001);

        discoverAt(-29.501, -51.001);

        assertClosed(osmId, false);
        assertEquals(
                "ChIJ-already-linked",
                jdbcTemplate.queryForObject(
                        "SELECT google_place_id FROM registration.place WHERE id = ?",
                        String.class,
                        osmId));
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = 'ChIJ-new-closed-link'",
                        Integer.class));
    }

    @Test
    @DisplayName(
            "A closed fallback hit leaves an own-base row whose Google source link points elsewhere")
    void closedFallbackKeepsDifferentGoogleSourceLink() throws Exception {
        stampCoverage();
        clearUsage(destination().getId());
        insertPlace("Local Other Link", -29.504, -51.004, true, false, 0.7);
        Long osmId = insertPlace("Linked Source Cafe", -29.504, -51.004, false, false, 0.4);
        jdbcTemplate.update(
                "INSERT INTO registration.place_source_link (place_id, source, external_id) VALUES (?, 'GOOGLE', 'ChIJ-source-already')",
                osmId);
        stubClosedHit("Linked Source Cafe", "ChIJ-new-closed-source", -29.504, -51.004);

        discoverAt(-29.504, -51.004);

        assertClosed(osmId, false);
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = 'ChIJ-new-closed-source'",
                        Integer.class));
        assertEquals(
                "ChIJ-source-already",
                jdbcTemplate.queryForObject(
                        "SELECT external_id FROM registration.place_source_link WHERE place_id = ? AND source = 'GOOGLE'",
                        String.class,
                        osmId));
    }

    @Test
    @DisplayName("A closed fallback hit with equal distance closes the lower own-base id")
    void closedFallbackTieBreaksToLowerId() throws Exception {
        stampCoverage();
        clearUsage(destination().getId());
        insertPlace("Local Tie", -29.505, -51.005, true, false, 0.7);
        Long lower = insertPlace("Tie Cafe", -29.505, -51.005, false, false, 0.4);
        Long higher = insertPlace("Tie Cafe", -29.505, -51.005, false, false, 0.4);
        stubClosedHit("Tie Cafe", "ChIJ-tie-cafe", -29.505, -51.005);

        discoverAt(-29.505, -51.005);

        assertTrue(lower < higher);
        assertClosed(lower, true);
        assertClosed(higher, false);
    }

    @Test
    @DisplayName(
            "An open fallback hit does not replace a stored Google id on a same-name own-base row")
    void openFallbackKeepsStoredGoogleId() throws Exception {
        stampCoverage();
        clearUsage(destination().getId());
        insertPlace("Local Open Keep", -29.506, -51.006, true, false, 0.7);
        Long osmId = insertPlace("Keep Cafe", -29.506, -51.006, false, false, 0.4);
        jdbcTemplate.update(
                "UPDATE registration.place SET google_place_id = 'ChIJ-kept-open' WHERE id = ?",
                osmId);
        stubGooglePlace("Keep Cafe", "ChIJ-other-open", -29.506, -51.006);

        discoverAt(-29.506, -51.006);

        assertEquals(
                "ChIJ-kept-open",
                jdbcTemplate.queryForObject(
                        "SELECT google_place_id FROM registration.place WHERE id = ?",
                        String.class,
                        osmId));
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = 'ChIJ-other-open'",
                        Integer.class));
    }

    @Test
    @DisplayName("A closed fallback hit leaves a differently named own-base row open")
    void closedFallbackKeepsDifferentName() throws Exception {
        stampCoverage();
        clearUsage(destination().getId());
        insertPlace("Local Other Name", -29.502, -51.002, true, false, 0.7);
        Long osmId = insertPlace("Other Cafe", -29.502, -51.002, false, false, 0.4);
        stubClosedHit("Closed Cafe", "ChIJ-other-name", -29.502, -51.002);

        discoverAt(-29.502, -51.002);

        assertClosed(osmId, false);
    }

    @Test
    @DisplayName("A closed fallback hit leaves a same-name own-base row beyond 50 m open")
    void closedFallbackKeepsFarSameName() throws Exception {
        stampCoverage();
        clearUsage(destination().getId());
        insertPlace("Local Far Name", -29.503, -51.003, true, false, 0.7);
        Long osmId = insertPlace("Far Cafe", -29.50354, -51.003, false, false, 0.4);
        stubClosedHit("Far Cafe", "ChIJ-far-cafe", -29.503, -51.003);

        discoverAt(-29.503, -51.003);

        assertClosed(osmId, false);
    }

    @Test
    @DisplayName("A closed fallback hit closes the published twin and leaves the hidden twin open")
    void closedFallbackSkipsCloserPendingReviewTwin() throws Exception {
        stampCoverage();
        clearUsage(destination().getId());
        insertPlace("Local Hidden Twin", -29.507, -51.007, true, false, 0.7);
        Long published = insertPlace("Review Cafe", -29.50736, -51.007, false, false, 0.4);
        Long hidden = insertPlace("Review Cafe", -29.507, -51.007, false, false, 0.4);
        jdbcTemplate.update(
                "UPDATE registration.place SET visibility = 'PENDING_REVIEW' WHERE id = ?", hidden);
        stubClosedHit("Review Cafe", "ChIJ-review-closed", -29.507, -51.007);

        discoverAt(-29.507, -51.007);

        assertClosed(published, true);
        assertClosed(hidden, false);
        assertEquals(
                "PENDING_REVIEW",
                jdbcTemplate.queryForObject(
                        "SELECT visibility FROM registration.place WHERE id = ?",
                        String.class,
                        hidden));
    }

    @Test
    @DisplayName("An open fallback hit matches the published twin and leaves the hidden twin alone")
    void openFallbackMatchesPublishedTwin() throws Exception {
        stampCoverage();
        clearUsage(destination().getId());
        insertPlace("Local Open Twin", -29.508, -51.008, true, false, 0.7);
        Long published = insertPlace("Open Review Cafe", -29.50836, -51.008, false, false, 0.4);
        Long hidden = insertPlace("Open Review Cafe", -29.508, -51.008, false, false, 0.4);
        jdbcTemplate.update(
                "UPDATE registration.place SET visibility = 'PENDING_REVIEW' WHERE id = ?", hidden);
        stubGooglePlace("Open Review Cafe", "ChIJ-review-open", -29.508, -51.008);

        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.508")
                                .param("longitude", "-51.008")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(org.hamcrest.Matchers.hasItem("Open Review Cafe")));
        assertEquals(
                "ChIJ-review-open",
                jdbcTemplate.queryForObject(
                        "SELECT google_place_id FROM registration.place WHERE id = ?",
                        String.class,
                        published));
        assertEquals(
                null,
                jdbcTemplate.queryForObject(
                        "SELECT google_place_id FROM registration.place WHERE id = ?",
                        String.class,
                        hidden));
        assertClosed(hidden, false);
        assertEquals(
                "PENDING_REVIEW",
                jdbcTemplate.queryForObject(
                        "SELECT visibility FROM registration.place WHERE id = ?",
                        String.class,
                        hidden));
    }

    @Test
    @DisplayName("A closed fallback hit closes the published survivor of an absorbed Google row")
    void closedFallbackClosesMergedSurvivor() throws Exception {
        stampCoverage();
        clearUsage(destination().getId());
        insertPlace("Local Merge Survivor", -29.509, -51.009, true, false, 0.7);
        Long survivor = insertPlace("Merge Cafe", -29.509, -51.009, false, false, 0.4);
        Long absorbed =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, google_place_id, origin, visibility, permanently_closed, destination_id, merged_into_id) "
                                + "VALUES ('Merge Cafe', 'Rua', -29.509, -51.009, 'ChIJ-merge-survivor', 'GOOGLE', 'PUBLISHED', FALSE, "
                                + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela'), ?) RETURNING id",
                        Long.class,
                        survivor);
        stubClosedHit("Merge Cafe", "ChIJ-merge-survivor", -29.509, -51.009);

        discoverAt(-29.509, -51.009);

        assertClosed(survivor, true);
        assertClosed(absorbed, false);
    }

    @Test
    @DisplayName("An open fallback hit updates the published survivor of an absorbed Google row")
    void openFallbackUpdatesMergedSurvivor() throws Exception {
        stampCoverage();
        clearUsage(destination().getId());
        insertPlace("Local Merge Open", -29.510, -51.010, true, false, 0.7);
        Long survivor = insertPlace("Merge Open Cafe", -29.510, -51.010, false, false, 0.4);
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, google_place_id, origin, visibility, permanently_closed, destination_id, merged_into_id) "
                        + "VALUES ('Merge Open Cafe', 'Rua', -29.510, -51.010, 'ChIJ-merge-open', 'GOOGLE', 'PUBLISHED', FALSE, "
                        + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela'), ?)",
                survivor);
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .name("Merge Open Cafe")
                                                .googlePlaceId("ChIJ-merge-open")
                                                .rating(4.6f)
                                                .latitude(-29.510)
                                                .longitude(-51.010)
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .googleTypes("cafe")
                                                .category("cafe")
                                                .build()),
                                null));

        discoverAt(-29.510, -51.010);

        assertEquals(
                "ChIJ-merge-open",
                jdbcTemplate.queryForObject(
                        "SELECT google_place_id FROM registration.place WHERE id = ?",
                        String.class,
                        survivor));
        assertEquals(
                4.6f,
                jdbcTemplate.queryForObject(
                        "SELECT rating FROM registration.place WHERE id = ?",
                        Float.class,
                        survivor),
                0.01f);
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = 'ChIJ-merge-open' AND id <> ?",
                        Integer.class,
                        survivor));
    }

    @Test
    @DisplayName("A Google failure still consumes the reserved quota")
    void failureKeepsQuotaConsumed() {
        stampCoverage();
        Destination destination = destination();
        clearUsage(destination.getId());
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenThrow(new IllegalStateException("google down"));

        googleFallbackService.supplement(destination, new Coordinates(-29.471, -50.971), 800, null);

        assertEquals(1, usage(destination.getId()));
    }

    private void stubClosedHit(String name, String googlePlaceId, double lat, double lon) {
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .name(name)
                                                .googlePlaceId(googlePlaceId)
                                                .permanentlyClosed(true)
                                                .latitude(lat)
                                                .longitude(lon)
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .googleTypes("cafe")
                                                .category("cafe")
                                                .build()),
                                null));
    }

    private void discoverAt(double lat, double lon) throws Exception {
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", String.valueOf(lat))
                                .param("longitude", String.valueOf(lon))
                                .param("radius", "800"))
                .andExpect(status().isOk());
    }

    private void assertClosed(Long id, boolean closed) {
        assertEquals(
                closed,
                jdbcTemplate.queryForObject(
                        "SELECT permanently_closed FROM registration.place WHERE id = ?",
                        Boolean.class,
                        id));
    }

    private Destination destination() {
        return destinationRepository.findBySlug("gramado-canela").orElseThrow();
    }

    private void clearUsage(Long destinationId) {
        jdbcTemplate.update(
                "DELETE FROM registration.google_call_usage WHERE destination_id = ?",
                destinationId);
    }

    private void setUsage(Long destinationId, int calls) {
        clearUsage(destinationId);
        jdbcTemplate.update(
                "INSERT INTO registration.google_call_usage (destination_id, usage_date, calls) VALUES (?, CURRENT_DATE, ?)",
                destinationId,
                calls);
    }

    private int usage(Long destinationId) {
        Integer calls =
                jdbcTemplate.queryForObject(
                        "SELECT COALESCE(SUM(calls), 0) FROM registration.google_call_usage WHERE destination_id = ? AND usage_date = CURRENT_DATE",
                        Integer.class,
                        destinationId);
        return calls == null ? 0 : calls;
    }

    private boolean waitForPhoto(String googlePlaceId) throws InterruptedException {
        for (int attempt = 0; attempt < 40; attempt++) {
            Integer count =
                    jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM registration.place_photos photo JOIN registration.place place ON place.id = photo.place_id WHERE place.google_place_id = ?",
                            Integer.class,
                            googlePlaceId);
            if (count != null && count > 0) {
                return true;
            }
            Thread.sleep(50);
        }
        return false;
    }

    private static void await(CountDownLatch start) {
        try {
            start.await();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
