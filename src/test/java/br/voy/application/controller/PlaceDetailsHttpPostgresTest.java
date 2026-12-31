package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.PlaceDetails;
import br.voy.domain.exception.googlePlaces.PlaceDetailsNotFoundApiClientException;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class PlaceDetailsHttpPostgresTest {

    private static final List<String> SEED_GOOGLE_IDS =
            List.of(
                    "ChIJsdUuyRc1GZURg7Hy1kfaAeU",
                    "ChIJkT12uPczGZURcExGzF48AoI",
                    "ChIJoW5_xxs2GZURGyI9uVrtAeY",
                    "ChIJWzOwRXM1GZURgCqEqfAbAiE",
                    "ChIJpQLdRlMzGZURHGysIJMbi3I",
                    "ChIJIYpuLR8xGZURIDT2A5S6Vog",
                    "ChIJ-ZdZYBc1GZURaaRRs7WmIAg",
                    "ChIJc9xQaBk1GZURAzZGz7paAeQ",
                    "ChIJYZJhix41GZURPZQ1hcAfIIo",
                    "ChIJCXYmbCY1GZURMMaJctqNAgQ",
                    "ChIJSpaceAdvCanelaTest01");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    @MockBean private GooglePlacesPort googlePlacesPort;

    @BeforeEach
    void googleMustNotServeLocalHits() {
        doThrow(new PlaceDetailsNotFoundApiClientException())
                .when(googlePlacesPort)
                .getPlaceDetails(anyString());
    }

    @Test
    @DisplayName("Must to open recommendation seed details from the local database")
    void mustToOpenRecommendationSeedDetailsFromTheLocalDatabase() throws Exception {
        for (String googlePlaceId : SEED_GOOGLE_IDS) {
            Integer count =
                    jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM registration.place WHERE google_place_id = ?",
                            Integer.class,
                            googlePlaceId);
            if (count == null || count == 0) {
                continue;
            }
            Long id =
                    jdbcTemplate.queryForObject(
                            "SELECT id FROM registration.place WHERE google_place_id = ?",
                            Long.class,
                            googlePlaceId);
            mockMvc.perform(get("/v1/places/" + googlePlaceId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.googlePlaceId").value(googlePlaceId))
                    .andExpect(jsonPath("$.id").value(id.intValue()))
                    .andExpect(jsonPath("$.name").isNotEmpty())
                    .andExpect(jsonPath("$.address").isNotEmpty())
                    .andExpect(jsonPath("$.latitude").isNumber())
                    .andExpect(jsonPath("$.longitude").isNumber())
                    .andExpect(jsonPath("$.businessHours").isArray())
                    .andExpect(jsonPath("$.photos").isArray());
            mockMvc.perform(get("/v1/places/" + id))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(id.intValue()))
                    .andExpect(jsonPath("$.googlePlaceId").value(googlePlaceId));
        }
        verify(googlePlacesPort, never()).getPlaceDetails(anyString());
    }

    @Test
    @DisplayName("Don't should return 404 for missing internal id without calling Google")
    void dontShouldReturn404ForMissingInternalIdWithoutCallingGoogle() throws Exception {
        mockMvc.perform(get("/v1/places/9999991"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Place was not found"));
        verify(googlePlacesPort, never()).getPlaceDetails(anyString());
    }

    @Test
    @DisplayName("Don't should return 404 when Google misses an unknown googlePlaceId")
    void dontShouldReturn404WhenGoogleMissesAnUnknownGooglePlaceId() throws Exception {
        mockMvc.perform(get("/v1/places/ChIJ-unknown-84"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Place was not found"));
        verify(googlePlacesPort).getPlaceDetails("ChIJ-unknown-84");
    }

    @Test
    @DisplayName("Don't should return 404 for pending review without calling Google")
    void dontShouldReturn404ForPendingReviewWithoutCallingGoogle() throws Exception {
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, google_place_id, visibility) "
                        + "VALUES ('Pending 84', 'Rua', -29.37, -50.87, 'OSM', 'ChIJ-pending-84', 'PENDING_REVIEW')");
        mockMvc.perform(get("/v1/places/ChIJ-pending-84"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Place was not found"));
        verify(googlePlacesPort, never()).getPlaceDetails(anyString());
    }

    @Test
    @DisplayName("Must to return published survivor for absorbed googlePlaceId")
    void mustToReturnPublishedSurvivorForAbsorbedGooglePlaceId() throws Exception {
        Long survivorId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, origin, google_place_id, visibility) "
                                + "VALUES ('Survivor 84', 'Rua', -29.37, -50.87, 'OSM', 'ChIJ-survivor-84', 'PUBLISHED') RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, google_place_id, visibility, merged_into_id) "
                        + "VALUES ('Absorbed 84', 'Rua', -29.37, -50.87, 'OSM', 'ChIJ-absorbed-84', 'PUBLISHED', ?)",
                survivorId);
        mockMvc.perform(get("/v1/places/ChIJ-absorbed-84"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(survivorId.intValue()))
                .andExpect(jsonPath("$.name").value("Survivor 84"));
        verify(googlePlacesPort, never()).getPlaceDetails(anyString());
    }

    @Test
    @DisplayName("Don't should return 404 when merge chain has no survivor")
    void dontShouldReturn404WhenMergeChainHasNoSurvivor() throws Exception {
        Long hiddenSurvivor =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, origin, google_place_id, visibility) "
                                + "VALUES ('Hidden Survivor 84', 'Rua', -29.37, -50.87, 'OSM', 'ChIJ-hidden-survivor-84', 'PENDING_REVIEW') RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, google_place_id, visibility, merged_into_id) "
                        + "VALUES ('Broken 84', 'Rua', -29.37, -50.87, 'OSM', 'ChIJ-broken-84', 'PUBLISHED', ?)",
                hiddenSurvivor);
        mockMvc.perform(get("/v1/places/ChIJ-broken-84"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Place was not found"));
        verify(googlePlacesPort, never()).getPlaceDetails(anyString());
    }

    @Test
    @DisplayName("Must to open Google source link when google_place_id column is empty")
    void mustToOpenGoogleSourceLinkWhenGooglePlaceIdColumnIsEmpty() throws Exception {
        Long id =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                                + "VALUES ('Linked 84', 'Rua', -29.37, -50.87, 'OSM', 'PUBLISHED') RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.place_source_link (place_id, source, external_id) VALUES (?, 'GOOGLE', 'ChIJ-link-84')",
                id);
        mockMvc.perform(get("/v1/places/ChIJ-link-84"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.intValue()))
                .andExpect(jsonPath("$.name").value("Linked 84"));
        verify(googlePlacesPort, never()).getPlaceDetails(anyString());
    }

    @Test
    @DisplayName("Must to open OSM place by internal id with null googlePlaceId")
    void mustToOpenOsmPlaceByInternalIdWithNullGooglePlaceId() throws Exception {
        Long id =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                                + "VALUES ('OSM 84', 'Rua', -29.37, -50.87, 'OSM', 'PUBLISHED') RETURNING id",
                        Long.class);
        mockMvc.perform(get("/v1/places/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.intValue()))
                .andExpect(jsonPath("$.name").value("OSM 84"))
                .andExpect(jsonPath("$.googlePlaceId").doesNotExist());
        verify(googlePlacesPort, never()).getPlaceDetails(anyString());
    }

    @Test
    @DisplayName("Must to open published closed place and zero coordinates")
    void mustToOpenPublishedClosedPlaceAndZeroCoordinates() throws Exception {
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, google_place_id, visibility, permanently_closed) "
                        + "VALUES ('Closed 84', 'Rua', 0, 0, 'GOOGLE', 'ChIJ-closed-84', 'PUBLISHED', TRUE)");
        mockMvc.perform(get("/v1/places/ChIJ-closed-84"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Closed 84"));
        verify(googlePlacesPort, never()).getPlaceDetails(anyString());
    }

    @Test
    @DisplayName("Must to return stored gallery and empty photos without downloading")
    void mustToReturnStoredGalleryAndEmptyPhotosWithoutDownloading() throws Exception {
        Long withPhoto =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, origin, google_place_id, visibility) "
                                + "VALUES ('Photo 84', 'Rua', -29.37, -50.87, 'GOOGLE', 'ChIJ-photo-84', 'PUBLISHED') RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.place_photos (place_id, photo_reference, height, width) VALUES (?, 'ref-84', 0, 0)",
                withPhoto);
        Long withoutPhoto =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, origin, google_place_id, visibility) "
                                + "VALUES ('No Photo 84', 'Rua', -29.37, -50.87, 'GOOGLE', 'ChIJ-nophoto-84', 'PUBLISHED') RETURNING id",
                        Long.class);

        mockMvc.perform(get("/v1/places/ChIJ-photo-84"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photos[0].photoReference").value("ref-84"));
        mockMvc.perform(get("/v1/places/" + withoutPhoto))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photos").isEmpty())
                .andExpect(jsonPath("$.businessHours").isEmpty());
        verify(googlePlacesPort, never()).getPlaceDetails(anyString());
    }

    @Test
    @DisplayName("Must to read Google on local miss without inserting a place")
    void mustToReadGoogleOnLocalMissWithoutInsertingAPlace() throws Exception {
        doReturn(
                        PlaceDetails.builder()
                                .googlePlaceId("ChIJ-fallback-84")
                                .name("Fallback 84")
                                .address("Rua Google")
                                .latitude(-29.37)
                                .longitude(-50.87)
                                .businessHours(List.of())
                                .photos(List.of())
                                .build())
                .when(googlePlacesPort)
                .getPlaceDetails("ChIJ-fallback-84");
        Integer before =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place", Integer.class);

        mockMvc.perform(get("/v1/places/ChIJ-fallback-84"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.googlePlaceId").value("ChIJ-fallback-84"))
                .andExpect(jsonPath("$.name").value("Fallback 84"))
                .andExpect(jsonPath("$.id").doesNotExist());

        Integer after =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place", Integer.class);
        assertEquals(before, after);
        verify(googlePlacesPort).getPlaceDetails("ChIJ-fallback-84");
    }
}
