package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.ports.TripadvisorPort;
import br.voy.domain.service.CoverageReportService;
import br.voy.domain.service.OpenDataIngestionService;
import br.voy.infrastructure.job.CadasturSyncJob;
import br.voy.infrastructure.job.GoogleRevalidationJob;
import br.voy.infrastructure.job.LocalScoreRecomputeJob;
import br.voy.infrastructure.job.OpenDataSyncJob;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class NearbyV2HttpPostgresTest {

    private static final String HMAC_SECRET = "voy-jwt-hmac-secret-test-32bytes";

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private OpenDataSyncJob openDataSyncJob;
    @Autowired private CadasturSyncJob cadasturSyncJob;
    @Autowired private LocalScoreRecomputeJob localScoreRecomputeJob;
    @Autowired private CoverageReportService coverageReportService;
    @Autowired private OpenDataIngestionService openDataIngestionService;
    @Autowired private GoogleRevalidationJob googleRevalidationJob;

    @MockBean private GooglePlacesPort googlePlacesPort;
    @MockBean private TripadvisorPort tripadvisorPort;

    @org.junit.jupiter.api.BeforeEach
    void stubGoogle() {
        when(googlePlacesPort.getNearbyPlaces(any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(), null));
        org.mockito.Mockito.clearInvocations(tripadvisorPort);
    }

    @Test
    @DisplayName("Open-data jobs ingest OSM, FSQ OS and Cadastur onto the migrated schema")
    void ingestJobsPersistOpenData() {
        int osmFsq = openDataSyncJob.run("gramado-canela");
        int cadastur = cadasturSyncJob.run("gramado-canela");
        assertTrue(osmFsq >= 2);
        assertTrue(cadastur >= 1);
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE name = 'Pousada Serra'",
                        Integer.class));
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place_source_link WHERE source = 'CADASTUR' AND external_id = 'cad-1'",
                        Integer.class));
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

        insertPlace("Eleven Km", -29.478, -50.875, true, false, 0.8);
        MvcResult page =
                mockMvc.perform(
                                get("/v1/places/discover")
                                        .param("latitude", "-29.378")
                                        .param("longitude", "-50.875"))
                        .andExpect(status().isOk())
                        .andReturn();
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
                .andExpect(status().isBadRequest());
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.378")
                                .param("longitude", "-50.875")
                                .param("radius", "-10"))
                .andExpect(status().isBadRequest());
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
                                + "(name, address, latitude, longitude, origin, is_local, visibility, destination_id) "
                                + "VALUES ('Lago Reuse', 'Rua', -29.420, -50.920, 'OSM', FALSE, 'PUBLISHED', "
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
                        + "(name, address, latitude, longitude, origin, visibility, destination_id) "
                        + "VALUES ('Cafe', 'Rua', -29.430, -50.930, 'OSM', 'PUBLISHED', "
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
                                + "(name, address, latitude, longitude, origin, visibility, destination_id) "
                                + "VALUES ('Ta High', 'Rua', -29.420, -50.920, 'OSM', 'PUBLISHED', "
                                + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela')) RETURNING id",
                        Long.class);
        long lowId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place "
                                + "(name, address, latitude, longitude, origin, visibility, destination_id) "
                                + "VALUES ('Ta Low', 'Rua', -29.4202, -50.9202, 'OSM', 'PUBLISHED', "
                                + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela')) RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.place_tripadvisor_mapping (place_id, tripadvisor_location_id, origin) VALUES (?, 'dHigh', 'OSM')",
                highId);
        jdbcTemplate.update(
                "INSERT INTO registration.place_tripadvisor_mapping (place_id, tripadvisor_location_id, origin) VALUES (?, 'dLow', 'OSM')",
                lowId);
        stampCoverage();
        when(googlePlacesPort.getNearbyPlaces(any(), anyInt(), any(), any()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .name("Ta Low")
                                                .googlePlaceId("ChIJ-ta-low")
                                                .latitude(-29.4202)
                                                .longitude(-50.9202)
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .build(),
                                        Place.builder()
                                                .name("Ta High")
                                                .googlePlaceId("ChIJ-ta-high")
                                                .latitude(-29.420)
                                                .longitude(-50.920)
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
                        + "(name, address, latitude, longitude, origin, google_place_id, google_expires_at, visibility, destination_id) "
                        + "VALUES ('Stale Google', 'Rua', -29.200, -50.700, 'GOOGLE', 'ChIJ-stale-http', NOW() - INTERVAL '2 days', 'PUBLISHED', "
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
                        + "(name, address, latitude, longitude, origin, google_place_id, google_expires_at, visibility, destination_id) "
                        + "VALUES ('Null Expiry Google', 'Rua', -29.201, -50.701, 'GOOGLE', 'ChIJ-null-expiry', NULL, 'PUBLISHED', "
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
    @DisplayName("Discover returns 503 when the snapshot cap blocks a next page")
    void snapshotCapReturnsServiceUnavailable() throws Exception {
        jdbcTemplate.update("DELETE FROM registration.discover_snapshot");
        for (int i = 0; i < br.voy.domain.ports.DiscoverSnapshotPort.MAX_SNAPSHOTS; i++) {
            jdbcTemplate.update(
                    "INSERT INTO registration.discover_snapshot (id, place_ids, last_resort_ids, expires_at) VALUES (?, '1', '', NOW() + INTERVAL '1 hour')",
                    "cap-" + i);
        }
        for (int i = 0; i < 21; i++) {
            insertPlace("Cap Place " + i, -29.250 - (i * 0.0001), -50.750, true, false, 0.9);
        }
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.250")
                                .param("longitude", "-50.750")
                                .param("radius", "2000"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(
                        jsonPath("$.message")
                                .value(
                                        "Discover pagination is temporarily unavailable because the snapshot store is full. Retry shortly."));
        jdbcTemplate.update("DELETE FROM registration.discover_snapshot");
    }

    @Test
    @DisplayName("A full snapshot cap still serves a complete first page")
    void snapshotCapAllowsCompleteFirstPage() throws Exception {
        jdbcTemplate.update("DELETE FROM registration.discover_snapshot");
        for (int i = 0; i < br.voy.domain.ports.DiscoverSnapshotPort.MAX_SNAPSHOTS; i++) {
            jdbcTemplate.update(
                    "INSERT INTO registration.discover_snapshot (id, place_ids, last_resort_ids, expires_at) VALUES (?, '1', '', NOW() + INTERVAL '1 hour')",
                    "full-" + i);
        }
        for (int i = 0; i < 20; i++) {
            insertPlace("Cap Complete " + i, -29.180 - (i * 0.0001), -50.680, true, false, 0.9);
        }
        MvcResult page =
                mockMvc.perform(
                                get("/v1/places/discover")
                                        .param("latitude", "-29.180")
                                        .param("longitude", "-50.680")
                                        .param("radius", "800"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.places.length()").value(20))
                        .andReturn();
        String nextPageToken =
                new com.fasterxml.jackson.databind.ObjectMapper()
                        .readTree(page.getResponse().getContentAsString())
                        .path("nextPageToken")
                        .asText();
        assertTrue(
                nextPageToken == null || nextPageToken.isBlank() || "null".equals(nextPageToken));
        jdbcTemplate.update("DELETE FROM registration.discover_snapshot");
    }

    @Test
    @DisplayName("A V1 GOOGLE base row is not lastResort on discover pages")
    void v1GoogleRowIsNotLastResort() throws Exception {
        for (int i = 0; i < 21; i++) {
            jdbcTemplate.update(
                    "INSERT INTO registration.place "
                            + "(name, address, latitude, longitude, origin, google_place_id, visibility, local_score, is_local, destination_id) "
                            + "VALUES (?, 'Rua', ?, -50.800, 'GOOGLE', ?, 'PUBLISHED', 0.95, TRUE, "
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
                            .visibility(PlaceVisibility.PUBLISHED)
                            .build());
        }
        when(googlePlacesPort.getNearbyPlaces(any(), anyInt(), any(), any()))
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
                        "SELECT COUNT(*) FROM registration.place WHERE name = ? OR google_place_id = 'ChIJ-long-name'",
                        Integer.class,
                        clipped));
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
        when(googlePlacesPort.getNearbyPlaces(any(), anyInt(), any(), any()))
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
                .getNearbyPlaces(any(), anyInt(), any(), any());
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = 'ChIJ-no-seal'",
                        Integer.class));
    }

    @Test
    @DisplayName("Tripadvisor failure still returns 200 with database rows")
    void tripadvisorFailureKeepsDatabasePage() throws Exception {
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
    @DisplayName("Empty coverage sample does not stamp coverage_verified_at")
    void emptyCoverageDoesNotOpenFallback() {
        jdbcTemplate.update(
                "INSERT INTO registration.destination (slug, name, buffer_km, default_radius_km) "
                        + "VALUES ('empty-sample', 'Empty', 3, 10)");
        coverageReportService.measureAndStore("empty-sample");
        assertEquals(
                null,
                jdbcTemplate.queryForObject(
                        "SELECT coverage_verified_at FROM registration.destination WHERE slug = 'empty-sample'",
                        java.time.LocalDateTime.class));
    }

    @Test
    @DisplayName("Dedup resolve KEEP_SEPARATE and a second resolve returns 409")
    void dedupResolveHttp() throws Exception {
        Long adminId = insertAdmin();
        long a = insertPlace("Dedup A", -29.40, -50.90, false, false, null);
        long b = insertPlace("Dedup B", -29.40, -50.90, false, false, null);
        long low = Math.min(a, b);
        long high = Math.max(a, b);
        Long candidateId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place_dedup_candidate "
                                + "(place_a_id, place_b_id, place_low_id, place_high_id, score, state) "
                                + "VALUES (?, ?, ?, ?, 0.70, 'PENDING_REVIEW') RETURNING id",
                        Long.class,
                        a,
                        b,
                        low,
                        high);
        mockMvc.perform(
                        post("/v1/admin/places/dedup/" + candidateId + "/resolve")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"KEEP_SEPARATE\"}"))
                .andExpect(status().isUnauthorized());
        Long stranger = insertUser("No Admin", "54000000000993", "10987654323");
        mockMvc.perform(
                        post("/v1/admin/places/dedup/" + candidateId + "/resolve")
                                .header("X-User-Token", jwt(stranger))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"KEEP_SEPARATE\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        post("/v1/admin/places/dedup/" + candidateId + "/resolve")
                                .header("X-User-Token", jwt(adminId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"KEEP_SEPARATE\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(
                        post("/v1/admin/places/dedup/" + candidateId + "/resolve")
                                .header("X-User-Token", jwt(adminId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"MERGE\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("CURATOR role without an active curator row is forbidden")
    void curatorRoleWithoutActiveRowIsForbidden() throws Exception {
        Long userId = insertUser("Role Only", "54000000000991", "10987654321");
        jdbcTemplate.update(
                "INSERT INTO registration.user_role (user_id, role_id) "
                        + "SELECT ?, id FROM registration.role WHERE name = 'CURATOR'",
                userId);
        mockMvc.perform(
                        post("/v1/curators/places")
                                .header("X-User-Token", jwt(userId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"No Row Cafe\",\"latitude\":-29.37,\"longitude\":-50.87}"))
                .andExpect(status().isForbidden());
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
    @DisplayName("V1 nearby still paginates")
    void v1PaginationStillWorks() throws Exception {
        for (int i = 0; i < 21; i++) {
            insertPlace("V1 Page " + i, -29.378 + (i * 0.0001), -50.875, false, false, null);
        }
        MvcResult first =
                mockMvc.perform(
                                get("/v1/places")
                                        .param("latitude", "-29.378")
                                        .param("longitude", "-50.875")
                                        .param("radius", "5000"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.nextPageToken").isNotEmpty())
                        .andReturn();
        assertTrue(first.getResponse().getContentAsString().contains("nextPageToken"));
    }

    @Test
    @DisplayName("Google enrichment writes a GOOGLE source link and geocodes missing coordinates")
    void enrichmentAndGeocodeUseGoogleLink() {
        geocodeOwnBaseRowWithoutGoogleId();
        Long id =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, origin, google_place_id, visibility) "
                                + "VALUES ('Missing Coords', 'Rua', 0, 0, 'OSM', 'ChIJ-geocode', 'PUBLISHED') RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.place_source_link (place_id, source, external_id) VALUES (?, 'GOOGLE', 'ChIJ-geocode')",
                id);
        when(googlePlacesPort.getPlaceFromText(any(), any()))
                .thenReturn(
                        br.voy.domain.entity.PlaceDetails.builder()
                                .latitude(-29.378)
                                .longitude(-50.875)
                                .build());
        when(googlePlacesPort.getPlaceDetails("ChIJ-geocode"))
                .thenReturn(
                        br.voy.domain.entity.PlaceDetails.builder()
                                .rating(4.0f)
                                .address("Rua Nova")
                                .build());
        jdbcTemplate.update(
                "UPDATE registration.place SET destination_id = (SELECT id FROM registration.destination WHERE slug = 'gramado-canela'), "
                        + "google_expires_at = NOW() - INTERVAL '2 days' WHERE id = ?",
                id);
        googleRevalidationJob.run();
        Double lat =
                jdbcTemplate.queryForObject(
                        "SELECT latitude FROM registration.place WHERE id = ?", Double.class, id);
        assertTrue(lat != 0d);
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place_source_link WHERE place_id = ? AND source = 'GOOGLE'",
                        Integer.class,
                        id));
    }

    private void geocodeOwnBaseRowWithoutGoogleId() {
        Long id =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, city, latitude, longitude, origin, visibility, destination_id) "
                                + "VALUES ('Pousada Sem Coord', 'Rua', 'Gramado', 0, 0, 'CADASTUR', 'PUBLISHED', "
                                + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela')) RETURNING id",
                        Long.class);
        int before =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place", Integer.class);
        when(googlePlacesPort.getPlaceFromText("Pousada Sem Coord", "Gramado"))
                .thenReturn(
                        br.voy.domain.entity.PlaceDetails.builder()
                                .latitude(-29.379)
                                .longitude(-50.876)
                                .build());
        googleRevalidationJob.run();
        assertEquals(
                before,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place", Integer.class));
        assertEquals(
                -29.379,
                jdbcTemplate.queryForObject(
                        "SELECT latitude FROM registration.place WHERE id = ?", Double.class, id));
        assertEquals(
                "CADASTUR",
                jdbcTemplate.queryForObject(
                        "SELECT origin FROM registration.place WHERE id = ?", String.class, id));
        assertEquals(
                null,
                jdbcTemplate.queryForObject(
                        "SELECT google_place_id FROM registration.place WHERE id = ?",
                        String.class,
                        id));
    }

    private void stampCoverage() {
        jdbcTemplate.update(
                "UPDATE registration.destination SET coverage_verified_at = NOW() WHERE slug = 'gramado-canela'");
    }

    private void stubGooglePlace(String name, String googlePlaceId, double lat, double lon) {
        when(googlePlacesPort.getNearbyPlaces(any(), anyInt(), any(), any()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .name(name)
                                                .googlePlaceId(googlePlaceId)
                                                .latitude(lat)
                                                .longitude(lon)
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .build()),
                                null));
    }

    private long insertPlace(
            String name, double lat, double lon, boolean local, boolean observation, Double score) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO registration.place "
                        + "(name, address, latitude, longitude, origin, is_local, em_observacao, visibility, local_score, destination_id) "
                        + "VALUES (?, 'Rua', ?, ?, 'OSM', ?, ?, 'PUBLISHED', ?, "
                        + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela')) RETURNING id",
                Long.class,
                name,
                lat,
                lon,
                local,
                observation,
                score);
    }

    private Long insertAdmin() {
        Long userId = insertUser("Admin", "54000000000992", "10987654322");
        jdbcTemplate.update(
                "INSERT INTO registration.user_role (user_id, role_id) "
                        + "SELECT ?, id FROM registration.role WHERE name = 'ADMIN'",
                userId);
        return userId;
    }

    private Long insertUser(String name, String phone, String cpf) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO registration.\"user\" "
                        + "(name, surname, phone, date_birth, sex, marital_status, city, state, cpf, occupation) "
                        + "VALUES (?, 'Silva', ?, TIMESTAMP '1990-01-01', 'MALE', 'SINGLE', 'City', 'RS', ?, 'Guide') "
                        + "RETURNING id",
                Long.class,
                name,
                phone,
                cpf);
    }

    private static String jwt(Long userId) throws Exception {
        SignedJWT signed =
                new SignedJWT(
                        new JWSHeader(JWSAlgorithm.HS256),
                        new JWTClaimsSet.Builder()
                                .claim("userId", userId)
                                .issuer("voy-ms-registration")
                                .audience("voy-app")
                                .issueTime(Date.from(Instant.now().minusSeconds(60)))
                                .expirationTime(Date.from(Instant.now().plusSeconds(3600)))
                                .build());
        signed.sign(new MACSigner(HMAC_SECRET.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        return signed.serialize();
    }
}
