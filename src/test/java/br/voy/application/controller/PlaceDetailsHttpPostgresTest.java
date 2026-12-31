package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.PlaceDetails;
import br.voy.domain.exception.googlePlaces.PlaceDetailsInvalidRequestApiClientException;
import br.voy.domain.exception.googlePlaces.PlaceDetailsNotFoundApiClientException;
import br.voy.domain.exception.googlePlaces.PlaceDetailsZeroResultsApiClientException;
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
            assertTrue(count != null && count > 0);
            Long id =
                    jdbcTemplate.queryForObject(
                            "SELECT id FROM registration.place WHERE google_place_id = ?",
                            Long.class,
                            googlePlaceId);
            expectSeedDetails(googlePlaceId, id);
            expectInternalId(id, googlePlaceId);
        }
        verifyGoogleNotCalled();
    }

    @Test
    @DisplayName("Don't should return 404 for missing internal id without calling Google")
    void dontShouldReturn404ForMissingInternalIdWithoutCallingGoogle() throws Exception {
        expectMissing("9999991");
        verifyGoogleNotCalled();
    }

    @Test
    @DisplayName("Don't should return 404 when Google misses an unknown googlePlaceId")
    void dontShouldReturn404WhenGoogleMissesAnUnknownGooglePlaceId() throws Exception {
        expectMissing("ChIJ-unknown-84");
        verify(googlePlacesPort).getPlaceDetails("ChIJ-unknown-84");
    }

    @Test
    @DisplayName("Don't should return 404 when Google returns zero results")
    void dontShouldReturn404WhenGoogleReturnsZeroResults() throws Exception {
        doThrow(new PlaceDetailsZeroResultsApiClientException())
                .when(googlePlacesPort)
                .getPlaceDetails("ChIJ-zero-84");
        expectMissing("ChIJ-zero-84");
        verify(googlePlacesPort).getPlaceDetails("ChIJ-zero-84");
    }

    @Test
    @DisplayName("Don't should return 404 when Google returns invalid request")
    void dontShouldReturn404WhenGoogleReturnsInvalidRequest() throws Exception {
        doThrow(new PlaceDetailsInvalidRequestApiClientException())
                .when(googlePlacesPort)
                .getPlaceDetails("ChIJ-invalid-84");
        expectMissing("ChIJ-invalid-84");
        verify(googlePlacesPort).getPlaceDetails("ChIJ-invalid-84");
    }

    @Test
    @DisplayName("Don't should return 404 for pending review without calling Google")
    void dontShouldReturn404ForPendingReviewWithoutCallingGoogle() throws Exception {
        insertPlace("Pending 84", "ChIJ-pending-84", "OSM", "PENDING_REVIEW", null, false);
        expectMissing("ChIJ-pending-84");
        verifyGoogleNotCalled();
    }

    @Test
    @DisplayName("Must to return published survivor for absorbed googlePlaceId")
    void mustToReturnPublishedSurvivorForAbsorbedGooglePlaceId() throws Exception {
        Long survivorId =
                insertPlace("Survivor 84", "ChIJ-survivor-84", "OSM", "PUBLISHED", null, false);
        insertPlace("Absorbed 84", "ChIJ-absorbed-84", "OSM", "PUBLISHED", survivorId, false);
        expectOkName("ChIJ-absorbed-84", survivorId, "Survivor 84");
        verifyGoogleNotCalled();
    }

    @Test
    @DisplayName("Don't should return 404 when merge chain has no survivor")
    void dontShouldReturn404WhenMergeChainHasNoSurvivor() throws Exception {
        Long hiddenSurvivor =
                insertPlace(
                        "Hidden Survivor 84",
                        "ChIJ-hidden-survivor-84",
                        "OSM",
                        "PENDING_REVIEW",
                        null,
                        false);
        insertPlace("Broken 84", "ChIJ-broken-84", "OSM", "PUBLISHED", hiddenSurvivor, false);
        expectMissing("ChIJ-broken-84");
        verifyGoogleNotCalled();
    }

    @Test
    @DisplayName("Must to open Google source link when google_place_id column is empty")
    void mustToOpenGoogleSourceLinkWhenGooglePlaceIdColumnIsEmpty() throws Exception {
        Long id = insertPlace("Linked 84", null, "OSM", "PUBLISHED", null, false);
        jdbcTemplate.update(
                "INSERT INTO registration.place_source_link (place_id, source, external_id) VALUES (?, 'GOOGLE', 'ChIJ-link-84')",
                id);
        expectOkName("ChIJ-link-84", id, "Linked 84");
        verifyGoogleNotCalled();
    }

    @Test
    @DisplayName("Must to open OSM place by internal id with null googlePlaceId")
    void mustToOpenOsmPlaceByInternalIdWithNullGooglePlaceId() throws Exception {
        Long id = insertPlace("OSM 84", null, "OSM", "PUBLISHED", null, false);
        mockMvc.perform(get("/v1/places/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.intValue()))
                .andExpect(jsonPath("$.name").value("OSM 84"))
                .andExpect(jsonPath("$.googlePlaceId").doesNotExist());
        verifyGoogleNotCalled();
    }

    @Test
    @DisplayName("Must to open published closed place and zero coordinates")
    void mustToOpenPublishedClosedPlaceAndZeroCoordinates() throws Exception {
        insertPlace("Closed 84", "ChIJ-closed-84", "GOOGLE", "PUBLISHED", null, true);
        mockMvc.perform(get("/v1/places/ChIJ-closed-84"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Closed 84"));
        verifyGoogleNotCalled();
    }

    @Test
    @DisplayName("Must to return stored gallery and empty photos without downloading")
    void mustToReturnStoredGalleryAndEmptyPhotosWithoutDownloading() throws Exception {
        Long withPhoto =
                insertPlace("Photo 84", "ChIJ-photo-84", "GOOGLE", "PUBLISHED", null, false);
        jdbcTemplate.update(
                "INSERT INTO registration.place_photos (place_id, photo_reference, height, width) VALUES (?, 'ref-84', 0, 0)",
                withPhoto);
        Long withoutPhoto =
                insertPlace("No Photo 84", "ChIJ-nophoto-84", "GOOGLE", "PUBLISHED", null, false);

        mockMvc.perform(get("/v1/places/ChIJ-photo-84"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photos[0].photoReference").value("ref-84"));
        mockMvc.perform(get("/v1/places/" + withoutPhoto))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photos").isEmpty())
                .andExpect(jsonPath("$.businessHours").isEmpty());
        verifyGoogleNotCalled();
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

    private Long insertPlace(
            String name,
            String googlePlaceId,
            String origin,
            String visibility,
            Long mergedIntoId,
            boolean closed) {
        double latitude = closed ? 0d : -29.37d;
        double longitude = closed ? 0d : -50.87d;
        return jdbcTemplate.queryForObject(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, google_place_id, visibility, merged_into_id, permanently_closed) "
                        + "VALUES (?, 'Rua', ?, ?, ?, ?, ?, ?, ?) RETURNING id",
                Long.class,
                name,
                latitude,
                longitude,
                origin,
                googlePlaceId,
                visibility,
                mergedIntoId,
                closed);
    }

    private void expectSeedDetails(String googlePlaceId, Long id) throws Exception {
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
    }

    private void expectInternalId(Long id, String googlePlaceId) throws Exception {
        mockMvc.perform(get("/v1/places/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.intValue()))
                .andExpect(jsonPath("$.googlePlaceId").value(googlePlaceId));
    }

    private void expectOkName(String pathId, Long id, String name) throws Exception {
        mockMvc.perform(get("/v1/places/" + pathId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.intValue()))
                .andExpect(jsonPath("$.name").value(name));
    }

    private void expectMissing(String pathId) throws Exception {
        mockMvc.perform(get("/v1/places/" + pathId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Place was not found"));
    }

    private void verifyGoogleNotCalled() {
        verify(googlePlacesPort, never()).getPlaceDetails(anyString());
    }
}
