package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class DiscoverHttpPostgresTest extends NearbyV2HttpPostgresFixture {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Test
    @DisplayName("Discover default radius is 10 km and invalid token is 422")
    void discoverHttpContract() throws Exception {
        insertPlace("Near Discover", -29.378, -50.875, true, false, 0.9);
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.378")
                                .param("longitude", "-50.875")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(org.hamcrest.Matchers.hasItem("Near Discover")));

        insertPlace("Nine Km", -28.5809, -50.200, true, false, 0.8);
        insertPlace("Eleven Km", -28.5988, -50.200, true, false, 0.8);
        MvcResult page =
                mockMvc.perform(
                                get("/v1/places/discover")
                                        .param("latitude", "-28.500")
                                        .param("longitude", "-50.200"))
                        .andExpect(status().isOk())
                        .andReturn();
        assertTrue(page.getResponse().getContentAsString().contains("Nine Km"));
        assertFalse(page.getResponse().getContentAsString().contains("Eleven Km"));

        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.378")
                                .param("longitude", "-50.875")
                                .param("nextPageToken", "not-a-token"))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.378")
                                .param("longitude", "-50.875")
                                .param("radius", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(
                        jsonPath("$.message").value("Radius must be a positive number of meters."));
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.378")
                                .param("longitude", "-50.875")
                                .param("radius", "-10"))
                .andExpect(status().isBadRequest())
                .andExpect(
                        jsonPath("$.message").value("Radius must be a positive number of meters."));
    }

    @Test
    @DisplayName("Observation rows sort last on discover, nearby and recommendations stay excluded")
    void observationOrderingOverHttp() throws Exception {
        jdbcTemplate.update(
                "INSERT INTO registration.tourist_hotspot "
                        + "(destination_id, name, latitude, longitude, radius_meters, weight) "
                        + "SELECT id, 'Centro', -29.378, -50.875, 800, 1 FROM registration.destination WHERE slug = 'gramado-canela'");
        insertPlace("Local Cafe", -29.379, -50.876, true, false, 0.95);
        insertPlace("Other Shop", -29.380, -50.877, false, false, 0.40);
        long trapId = insertPlace("Hotspot Trap", -29.3781, -50.8751, false, false, 0.20);
        assertEquals(
                Boolean.FALSE,
                jdbcTemplate.queryForObject(
                        "SELECT em_observacao FROM registration.place WHERE id = ?",
                        Boolean.class,
                        trapId));
        localScoreRecomputeJob.run();
        assertEquals(
                Boolean.TRUE,
                jdbcTemplate.queryForObject(
                        "SELECT em_observacao FROM registration.place WHERE id = ?",
                        Boolean.class,
                        trapId));

        MvcResult discover =
                mockMvc.perform(
                                get("/v1/places/discover")
                                        .param("latitude", "-29.378")
                                        .param("longitude", "-50.875"))
                        .andExpect(status().isOk())
                        .andReturn();
        String body = discover.getResponse().getContentAsString();
        assertTrue(body.indexOf("Local Cafe") < body.indexOf("Other Shop"));
        assertTrue(body.indexOf("Other Shop") < body.indexOf("Hotspot Trap"));

        MvcResult recommendations =
                mockMvc.perform(
                                get("/v1/places/recommendations")
                                        .param("latitude", "-29.378")
                                        .param("longitude", "-50.875"))
                        .andExpect(status().isOk())
                        .andReturn();
        String recs = recommendations.getResponse().getContentAsString();
        assertFalse(recs.contains("Local Cafe"));
        assertFalse(recs.contains("Other Shop"));
        assertFalse(recs.contains("VOY_RECOMMENDED"));
    }

    @Test
    @DisplayName("Discover fallback reuses an OSM row and keeps origin OSM")
    void fallbackReusesOwnBaseRow() throws Exception {
        long osmId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place "
                                + "(name, address, latitude, longitude, origin, is_local, visibility, category, google_types, destination_id) "
                                + "VALUES ('Lago Reuse', 'Rua', -29.420, -50.920, 'OSM', FALSE, 'PUBLISHED', 'cafe', 'cafe', "
                                + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela')) RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.place_source_link (place_id, source, external_id, linked_at) "
                        + "VALUES (?, 'OSM', 'node/reuse', NOW())",
                osmId);
        stampCoverage();
        stubGooglePlace("Lago Reuse", "ChIJ-reuse", -29.420, -50.920);

        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.420")
                                .param("longitude", "-50.920")
                                .param("radius", "800"))
                .andExpect(status().isOk());
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE name = 'Lago Reuse'",
                        Integer.class));
        assertEquals(
                "OSM",
                jdbcTemplate.queryForObject(
                        "SELECT origin FROM registration.place WHERE id = ?", String.class, osmId));
        assertEquals(
                null,
                jdbcTemplate.queryForObject(
                        "SELECT expires_at FROM registration.place WHERE id = ?",
                        java.sql.Timestamp.class,
                        osmId));
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.420")
                                .param("longitude", "-50.920")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[?(@.name=='Lago Reuse')].lastResort")
                                .value(org.hamcrest.Matchers.hasItem(false)));
    }

    @Test
    @DisplayName("Cafe and Cafe Colonial within 50 m stay separate rows")
    void cafeAndCafeColonialStaySeparate() throws Exception {
        jdbcTemplate.update(
                "INSERT INTO registration.place "
                        + "(name, address, latitude, longitude, origin, visibility, category, google_types, destination_id) "
                        + "VALUES ('Cafe', 'Rua', -29.430, -50.930, 'OSM', 'PUBLISHED', 'cafe', 'cafe', "
                        + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela'))");
        stampCoverage();
        stubGooglePlace("Cafe Colonial", "ChIJ-cafe-colonial", -29.430, -50.930);
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.430")
                                .param("longitude", "-50.930")
                                .param("radius", "400"))
                .andExpect(status().isOk());
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE name = 'Cafe'",
                        Integer.class));
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE name = 'Cafe Colonial'",
                        Integer.class));
    }

    @Test
    @DisplayName("Unscored last-resort rows keep Tripadvisor score order after the combined sort")
    void tripadvisorScoreOrdersLastResortRows() throws Exception {
        long highId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place "
                                + "(name, address, latitude, longitude, origin, visibility, category, google_types, destination_id) "
                                + "VALUES ('Ta High', 'Rua', -29.420, -50.920, 'OSM', 'PUBLISHED', 'cafe', 'cafe', "
                                + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela')) RETURNING id",
                        Long.class);
        long lowId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place "
                                + "(name, address, latitude, longitude, origin, visibility, category, google_types, destination_id) "
                                + "VALUES ('Ta Low', 'Rua', -29.4202, -50.9202, 'OSM', 'PUBLISHED', 'cafe', 'cafe', "
                                + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela')) RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.place_tripadvisor_mapping (place_id, tripadvisor_location_id, origin) VALUES (?, 'dHigh', 'OSM')",
                highId);
        jdbcTemplate.update(
                "INSERT INTO registration.place_tripadvisor_mapping (place_id, tripadvisor_location_id, origin) VALUES (?, 'dLow', 'OSM')",
                lowId);
        stampCoverage();
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .name("Ta Low")
                                                .googlePlaceId("ChIJ-ta-low")
                                                .latitude(-29.4202)
                                                .longitude(-50.9202)
                                                .googleTypes("cafe")
                                                .category("cafe")
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .build(),
                                        Place.builder()
                                                .name("Ta High")
                                                .googlePlaceId("ChIJ-ta-high")
                                                .latitude(-29.420)
                                                .longitude(-50.920)
                                                .googleTypes("cafe")
                                                .category("cafe")
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .build()),
                                null));
        when(tripadvisorPort.scoreOnly("dHigh")).thenReturn(java.util.Optional.of(4.9));
        when(tripadvisorPort.scoreOnly("dLow")).thenReturn(java.util.Optional.of(3.1));

        MvcResult result =
                mockMvc.perform(
                                get("/v1/places/discover")
                                        .param("latitude", "-29.420")
                                        .param("longitude", "-50.920")
                                        .param("radius", "200"))
                        .andExpect(status().isOk())
                        .andReturn();
        String body = result.getResponse().getContentAsString();
        assertTrue(body.indexOf("Ta High") < body.indexOf("Ta Low"));
        assertTrue(body.contains("4.9"));
    }

    @Test
    @DisplayName("An expired Google row is still served by GET nearby")
    void expiredGoogleRowStillServedByGet() throws Exception {
        jdbcTemplate.update(
                "INSERT INTO registration.place "
                        + "(name, address, latitude, longitude, origin, google_place_id, google_expires_at, visibility, category, google_types, destination_id) "
                        + "VALUES ('Stale Google', 'Rua', -29.200, -50.700, 'GOOGLE', 'ChIJ-stale-http', NOW() - INTERVAL '2 days', 'PUBLISHED', 'cafe', 'cafe', "
                        + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela'))");
        mockMvc.perform(
                        get("/v1/places")
                                .param("latitude", "-29.200")
                                .param("longitude", "-50.700")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(org.hamcrest.Matchers.hasItem("Stale Google")));
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.200")
                                .param("longitude", "-50.700")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[?(@.name=='Stale Google')].googleStale")
                                .value(org.hamcrest.Matchers.hasItem(true)));
        jdbcTemplate.update(
                "INSERT INTO registration.place "
                        + "(name, address, latitude, longitude, origin, google_place_id, google_expires_at, visibility, category, google_types, destination_id) "
                        + "VALUES ('Null Expiry Google', 'Rua', -29.201, -50.701, 'GOOGLE', 'ChIJ-null-expiry', NULL, 'PUBLISHED', 'cafe', 'cafe', "
                        + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela'))");
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.201")
                                .param("longitude", "-50.701")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[?(@.name=='Null Expiry Google')].googleStale")
                                .value(org.hamcrest.Matchers.hasItem(true)));
    }

    @Test
    @DisplayName("A V1 GOOGLE base row is not lastResort on discover pages")
    void v1GoogleRowIsNotLastResort() throws Exception {
        for (int i = 0; i < 21; i++) {
            jdbcTemplate.update(
                    "INSERT INTO registration.place "
                            + "(name, address, latitude, longitude, origin, google_place_id, visibility, local_score, is_local, category, google_types, destination_id) "
                            + "VALUES (?, 'Rua', ?, -50.800, 'GOOGLE', ?, 'PUBLISHED', 0.95, TRUE, 'cafe', 'cafe', "
                            + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela'))",
                    "V1 Google " + i,
                    -29.310 - (i * 0.0001),
                    "ChIJ-v1-" + i);
        }
        MvcResult first =
                mockMvc.perform(
                                get("/v1/places/discover")
                                        .param("latitude", "-29.310")
                                        .param("longitude", "-50.800")
                                        .param("radius", "2000"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.places[0].lastResort").value(false))
                        .andReturn();
        String token =
                new com.fasterxml.jackson.databind.ObjectMapper()
                        .readTree(first.getResponse().getContentAsString())
                        .path("nextPageToken")
                        .asText();
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.310")
                                .param("longitude", "-50.800")
                                .param("radius", "2000")
                                .param("nextPageToken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.places[0].lastResort").value(false));
        org.mockito.Mockito.verify(tripadvisorPort, org.mockito.Mockito.never())
                .scoreOnly(org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("A real fallback row stays lastResort on page 1 and page 2")
    void fallbackRowIsLastResortOnBothPages() throws Exception {
        stampCoverage();
        List<Place> google = new java.util.ArrayList<>();
        for (int i = 0; i < 21; i++) {
            google.add(
                    Place.builder()
                            .name("Fallback Page " + i)
                            .googlePlaceId("ChIJ-fb-" + i)
                            .latitude(-29.300 - (i * 0.0001))
                            .longitude(-50.790)
                            .googleTypes("cafe")
                            .category("cafe")
                            .visibility(PlaceVisibility.PUBLISHED)
                            .build());
        }
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(google, null));
        MvcResult first =
                mockMvc.perform(
                                get("/v1/places/discover")
                                        .param("latitude", "-29.300")
                                        .param("longitude", "-50.790")
                                        .param("radius", "1500"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.places[0].lastResort").value(true))
                        .andReturn();
        String token =
                new com.fasterxml.jackson.databind.ObjectMapper()
                        .readTree(first.getResponse().getContentAsString())
                        .path("nextPageToken")
                        .asText();
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.300")
                                .param("longitude", "-50.790")
                                .param("radius", "1500")
                                .param("nextPageToken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.places[0].lastResort").value(true));
    }

    @Test
    @DisplayName("Discover nextPageToken is bound to the original query")
    void discoverTokenBoundToQuery() throws Exception {
        for (int i = 0; i < 21; i++) {
            insertPlace("Page Place " + i, -29.360 - (i * 0.0001), -50.860, true, false, 0.9);
        }
        MvcResult first =
                mockMvc.perform(
                                get("/v1/places/discover")
                                        .param("latitude", "-29.360")
                                        .param("longitude", "-50.860")
                                        .param("radius", "2000"))
                        .andExpect(status().isOk())
                        .andReturn();
        String token =
                new com.fasterxml.jackson.databind.ObjectMapper()
                        .readTree(first.getResponse().getContentAsString())
                        .path("nextPageToken")
                        .asText();
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.361")
                                .param("longitude", "-50.860")
                                .param("radius", "2000")
                                .param("nextPageToken", token))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.360")
                                .param("longitude", "-50.860")
                                .param("radius", "2000")
                                .param("nextPageToken", token))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Hiding a place between discover pages does not skip or repeat later ids")
    void hiddenPlaceBetweenPagesDoesNotSkip() throws Exception {
        List<Long> ids = new java.util.ArrayList<>();
        for (int i = 0; i < 25; i++) {
            ids.add(
                    insertPlace(
                            "Frozen " + i,
                            -29.330 - (i * 0.0001),
                            -50.830,
                            true,
                            false,
                            0.95 - (i * 0.001)));
        }
        MvcResult first =
                mockMvc.perform(
                                get("/v1/places/discover")
                                        .param("latitude", "-29.330")
                                        .param("longitude", "-50.830")
                                        .param("radius", "3000"))
                        .andExpect(status().isOk())
                        .andReturn();
        var firstJson =
                new com.fasterxml.jackson.databind.ObjectMapper()
                        .readTree(first.getResponse().getContentAsString());
        String token = firstJson.path("nextPageToken").asText();
        Long hiddenId = firstJson.path("places").path(0).path("id").asLong();
        jdbcTemplate.update(
                "UPDATE registration.place SET visibility = 'PENDING_REVIEW' WHERE id = ?",
                hiddenId);
        MvcResult second =
                mockMvc.perform(
                                get("/v1/places/discover")
                                        .param("latitude", "-29.330")
                                        .param("longitude", "-50.830")
                                        .param("radius", "3000")
                                        .param("nextPageToken", token))
                        .andExpect(status().isOk())
                        .andReturn();
        var secondJson =
                new com.fasterxml.jackson.databind.ObjectMapper()
                        .readTree(second.getResponse().getContentAsString());
        java.util.Set<Long> seen = new java.util.HashSet<>();
        for (var node : firstJson.path("places")) {
            seen.add(node.path("id").asLong());
        }
        for (var node : secondJson.path("places")) {
            long id = node.path("id").asLong();
            assertTrue(seen.add(id));
        }
        assertEquals(25, seen.size());
    }

    @Test
    @DisplayName("Fallback reuses an OSM row whose stored name was clipped to 50 characters")
    void fallbackMatchesClippedLongName() throws Exception {
        String longName = "Pousada Recanto das Hortensias no Vale Encantado Gramado";
        String clipped = longName.substring(0, 50);
        long osmId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place "
                                + "(name, address, latitude, longitude, origin, visibility, destination_id) "
                                + "VALUES (?, 'Rua', -29.441, -50.941, 'OSM', 'PUBLISHED', "
                                + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela')) RETURNING id",
                        Long.class,
                        clipped);
        stampCoverage();
        stubGooglePlace(longName, "ChIJ-long-name", -29.441, -50.941);
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.441")
                                .param("longitude", "-50.941")
                                .param("radius", "800"))
                .andExpect(status().isOk());
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE id = ? AND google_place_id = 'ChIJ-long-name'",
                        Integer.class,
                        osmId));
        assertEquals(
                "OSM",
                jdbcTemplate.queryForObject(
                        "SELECT origin FROM registration.place WHERE id = ?", String.class, osmId));
    }

    @Test
    @DisplayName("Google failure still returns 200 with database rows")
    void googleFailureKeepsDatabasePage() throws Exception {
        insertPlace("Db Survives", -29.520, -50.990, true, false, 0.7);
        stampCoverage();
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenThrow(new IllegalStateException("google down"));

        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.520")
                                .param("longitude", "-50.990")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(org.hamcrest.Matchers.hasItem("Db Survives")));
    }

    @Test
    @DisplayName("Unverified coverage keeps discover on the database and never calls Google")
    void unverifiedCoverageSkipsGoogle() throws Exception {
        insertPlace("Local Only", -29.530, -50.995, true, false, 0.7);
        jdbcTemplate.update(
                "UPDATE registration.destination SET coverage_verified_at = NULL WHERE slug = 'gramado-canela'");
        stubGooglePlace("Should Not Appear", "ChIJ-no-seal", -29.530, -50.995);

        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.530")
                                .param("longitude", "-50.995")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(org.hamcrest.Matchers.hasItem("Local Only")))
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(
                                        org.hamcrest.Matchers.not(
                                                org.hamcrest.Matchers.hasItem(
                                                        "Should Not Appear"))));
        org.mockito.Mockito.verify(googlePlacesPort, org.mockito.Mockito.never())
                .getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any());
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = 'ChIJ-no-seal'",
                        Integer.class));
    }

    @Test
    @DisplayName("Unmapped fallback persists Google rows without calling Tripadvisor")
    void unmappedFallbackPersistsWithoutTripadvisor() throws Exception {
        insertPlace("Db Only", -29.512, -50.988, true, false, 0.7);
        stampCoverage();
        stubGooglePlace("Google Extra", "ChIJ-http-fallback", -29.512, -50.988);

        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.512")
                                .param("longitude", "-50.988")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(org.hamcrest.Matchers.hasItem("Db Only")));
        org.mockito.Mockito.verify(tripadvisorPort, org.mockito.Mockito.never())
                .scoreOnly(org.mockito.ArgumentMatchers.any());
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = 'ChIJ-http-fallback'",
                        Integer.class));
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place_source_link WHERE source = 'TRIPADVISOR' AND external_id = 'd999'",
                        Integer.class));
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM information_schema.columns WHERE table_name = 'place' AND column_name LIKE '%tripadvisor%'",
                        Integer.class));
    }

    @Test
    @DisplayName("Pending review stays hidden from nearby, discover and recommendations")
    void pendingReviewHiddenFromPublicLists() throws Exception {
        insertPlace("Visible Neighbor", -29.505, -50.995, true, false, 0.9);
        jdbcTemplate.update(
                "INSERT INTO registration.place "
                        + "(name, address, latitude, longitude, origin, is_local, em_observacao, visibility, destination_id) "
                        + "VALUES ('Hidden Review', 'Rua', -29.505, -50.995, 'OSM', FALSE, FALSE, 'PENDING_REVIEW', "
                        + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela'))");

        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.505")
                                .param("longitude", "-50.995")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(org.hamcrest.Matchers.hasItem("Visible Neighbor")))
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(
                                        org.hamcrest.Matchers.not(
                                                org.hamcrest.Matchers.hasItem("Hidden Review"))));
        mockMvc.perform(
                        get("/v1/places")
                                .param("latitude", "-29.505")
                                .param("longitude", "-50.995")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(
                                        org.hamcrest.Matchers.not(
                                                org.hamcrest.Matchers.hasItem("Hidden Review"))));
        mockMvc.perform(
                        get("/v1/places/recommendations")
                                .param("latitude", "-29.378")
                                .param("longitude", "-50.875")
                                .param("pageSize", "20"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(
                                        org.hamcrest.Matchers.not(
                                                org.hamcrest.Matchers.hasItem("Hidden Review"))));
    }

    @Test
    @DisplayName("A typed discover request does not append an off-type last-resort row")
    void typedDiscoverDropsOffTypeFallback() throws Exception {
        insertPlace("Local Viewpoint", -29.455, -50.955, true, false, 0.9);
        jdbcTemplate.update(
                "UPDATE registration.place SET category = 'viewpoint' WHERE name = 'Local Viewpoint'");
        stampCoverage();
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .name("Off Type Cafe")
                                                .googlePlaceId("ChIJ-off-type")
                                                .latitude(-29.455)
                                                .longitude(-50.955)
                                                .category("restaurant")
                                                .googleTypes("restaurant")
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .build()),
                                null));
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.455")
                                .param("longitude", "-50.955")
                                .param("radius", "800")
                                .param("placeType", "viewpoint"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(org.hamcrest.Matchers.hasItem("Local Viewpoint")))
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(
                                        org.hamcrest.Matchers.not(
                                                org.hamcrest.Matchers.hasItem("Off Type Cafe"))));
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = 'ChIJ-off-type'",
                        Integer.class));
    }

    @Test
    @DisplayName("A closed Google hit with a long name closes the clipped OSM row")
    void closedFallbackClosesClippedLongOsmName() throws Exception {
        String longName = "Pousada Recanto das Hortensias no Vale Encantado Gramado";
        String clipped = longName.substring(0, 50);
        insertPlace("Open Neighbor Closed Long", -29.211, -50.711, true, false, 0.8);
        Long osmId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place "
                                + "(name, address, latitude, longitude, origin, visibility, destination_id) "
                                + "VALUES (?, 'Rua', -29.211, -50.711, 'OSM', 'PUBLISHED', "
                                + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela')) RETURNING id",
                        Long.class,
                        clipped);
        stampCoverage();
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .name(longName)
                                                .googlePlaceId("ChIJ-closed-long")
                                                .latitude(-29.211)
                                                .longitude(-50.711)
                                                .permanentlyClosed(true)
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .build()),
                                null));
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.2111")
                                .param("longitude", "-50.7111")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(
                                        org.hamcrest.Matchers.not(
                                                org.hamcrest.Matchers.hasItem(clipped))));
        assertEquals(
                Boolean.TRUE,
                jdbcTemplate.queryForObject(
                        "SELECT permanently_closed FROM registration.place WHERE id = ?",
                        Boolean.class,
                        osmId));
    }

    @Test
    @DisplayName("A permanently closed Google fallback row is not persisted or returned")
    void closedFallbackRowIsDropped() throws Exception {
        insertPlace("Open Local", -29.465, -50.965, true, false, 0.8);
        stampCoverage();
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .name("Closed Resort")
                                                .googlePlaceId("ChIJ-closed")
                                                .latitude(-29.465)
                                                .longitude(-50.965)
                                                .permanentlyClosed(true)
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .build()),
                                null));
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.465")
                                .param("longitude", "-50.965")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(
                                        org.hamcrest.Matchers.not(
                                                org.hamcrest.Matchers.hasItem("Closed Resort"))));
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = 'ChIJ-closed'",
                        Integer.class));
    }

    @Test
    @DisplayName("A mapped Tripadvisor failure still returns the last-resort page")
    void mappedTripadvisorFailureKeepsLastResortPage() throws Exception {
        stampCoverage();
        stubGooglePlace("Mapped Fallback", "ChIJ-mapped-ta", -29.475, -50.975);
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.475")
                                .param("longitude", "-50.975")
                                .param("radius", "800"))
                .andExpect(status().isOk());
        Long placeId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.place WHERE google_place_id = 'ChIJ-mapped-ta'",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.place_tripadvisor_mapping (place_id, tripadvisor_location_id, origin) VALUES (?, 'dFail', 'GOOGLE')",
                placeId);
        when(tripadvisorPort.scoreOnly("dFail")).thenThrow(new IllegalStateException("ta down"));
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.475")
                                .param("longitude", "-50.975")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(org.hamcrest.Matchers.hasItem("Mapped Fallback")));
    }

    @Test
    @DisplayName("Slow photo download does not drop persisted fallback rows")
    void slowPhotoFetchStillPersistsFallback() throws Exception {
        insertPlace("Photo Local", -29.485, -50.985, true, false, 0.7);
        stampCoverage();
        when(googlePlacesPort.getNearbyPlaces(any(), anyInt(), any(), any()))
                .thenAnswer(
                        invocation -> {
                            Thread.sleep(3000);
                            return new NearbyPlaces(List.of(), null);
                        });
        stubGooglePlace("Photo Fallback", "ChIJ-photo-fallback", -29.485, -50.985);
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.485")
                                .param("longitude", "-50.985")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(org.hamcrest.Matchers.hasItem("Photo Fallback")));
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = 'ChIJ-photo-fallback'",
                        Integer.class));
        org.mockito.Mockito.verify(googlePlacesPort, org.mockito.Mockito.never())
                .getNearbyPlaces(any(), anyInt(), any(), any());
    }

    @Test
    @DisplayName("placeType attraction and tourist_attraction keep OSM and Google rows")
    void placeTypeMapsOsmAttractionToGoogle() throws Exception {
        stampCoverage();
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility, category, is_local, local_score) "
                        + "VALUES ('Osm Attraction', 'Rua', -29.210, -50.710, 'OSM', 'PUBLISHED', 'attraction', TRUE, 0.9)");
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .name("Google Attraction")
                                                .googlePlaceId("ChIJ-google-attraction")
                                                .googleTypes("tourist_attraction")
                                                .latitude(-29.210)
                                                .longitude(-50.710)
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .build()),
                                null));

        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.2101")
                                .param("longitude", "-50.7101")
                                .param("radius", "800")
                                .param("placeType", "attraction"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(org.hamcrest.Matchers.hasItem("Osm Attraction")))
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(org.hamcrest.Matchers.hasItem("Google Attraction")));
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.2101")
                                .param("longitude", "-50.7101")
                                .param("radius", "800")
                                .param("placeType", "tourist_attraction"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(org.hamcrest.Matchers.hasItem("Osm Attraction")))
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(org.hamcrest.Matchers.hasItem("Google Attraction")));
    }

    @Test
    @DisplayName("Fallback matches an OSM row whose name differs only by case and accent")
    void fallbackMatchesAccentVariant() throws Exception {
        stampCoverage();
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility, category) "
                        + "VALUES ('Café Colonial', 'Rua', -29.211, -50.711, 'OSM', 'PUBLISHED', 'cafe')");
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .name("cafe colonial")
                                                .googlePlaceId("ChIJ-accent-fallback")
                                                .latitude(-29.211)
                                                .longitude(-50.711)
                                                .googleTypes("cafe")
                                                .category("cafe")
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .build()),
                                null));

        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.2111")
                                .param("longitude", "-50.7111")
                                .param("radius", "800"))
                .andExpect(status().isOk());
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE name IN ('Café Colonial', 'cafe colonial')",
                        Integer.class));
        assertEquals(
                "ChIJ-accent-fallback",
                jdbcTemplate.queryForObject(
                        "SELECT google_place_id FROM registration.place WHERE name IN ('Café Colonial', 'cafe colonial')",
                        String.class));
    }
}
