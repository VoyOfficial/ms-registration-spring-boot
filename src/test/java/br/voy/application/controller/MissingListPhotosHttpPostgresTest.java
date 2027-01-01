package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.PlaceDetails;
import br.voy.domain.entity.PlacePhoto;
import br.voy.domain.exception.googlePlaces.ListPhotoFetchException;
import br.voy.domain.exception.googlePlaces.PlaceDetailsNotFoundApiClientException;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.ports.TripadvisorPort;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashSet;
import java.util.Set;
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
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(properties = {"voy.places.fallback.timeout-ms=400"})
@AutoConfigureMockMvc
class MissingListPhotosHttpPostgresTest {

    private static final String TEST_GOOGLE_ID = "ChIJSpaceAdvCanelaTest01";
    private static final ObjectMapper MAPPER = new ObjectMapper();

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
    @MockBean private TripadvisorPort tripadvisorPort;

    @BeforeEach
    void resetPhotosAndGoogle() {
        jdbcTemplate.update("DELETE FROM registration.place_photos");
        jdbcTemplate.update(
                "UPDATE registration.place SET principal_photo = '', photo_checked_at = NULL");
        jdbcTemplate.update("DELETE FROM registration.google_call_usage");
        when(googlePlacesPort.getPlaceDetailsWithoutPhotos(any()))
                .thenAnswer(
                        invocation -> {
                            String googleId = invocation.getArgument(0);
                            if (TEST_GOOGLE_ID.equals(googleId)) {
                                throw new PlaceDetailsNotFoundApiClientException();
                            }
                            return PlaceDetails.builder()
                                    .googlePlaceId(googleId)
                                    .principalPhotoReference("ref-" + googleId)
                                    .build();
                        });
        when(googlePlacesPort.fetchListPhoto(any()))
                .thenAnswer(
                        invocation ->
                                PlacePhoto.builder()
                                        .photoReference(invocation.getArgument(0))
                                        .imageBase64("AQID")
                                        .build());
    }

    @Test
    @DisplayName("Recommendations fill missing seed photos for real Google ids")
    void recommendationsFillMissingSeedPhotos() throws Exception {
        MvcResult result =
                mockMvc.perform(
                                get("/v1/places/recommendations")
                                        .param("latitude", "-29.3746")
                                        .param("longitude", "-50.8764")
                                        .param("pageSize", "20"))
                        .andExpect(status().isOk())
                        .andReturn();
        JsonNode places = MAPPER.readTree(result.getResponse().getContentAsString()).path("places");
        assertTrue(places.size() >= 11);
        int realWithPhoto = 0;
        for (JsonNode place : places) {
            String googleId = place.path("googlePlaceId").asText();
            if (TEST_GOOGLE_ID.equals(googleId)) {
                continue;
            }
            assertFalse(place.path("photo").asText("").isBlank());
            realWithPhoto++;
        }
        assertTrue(realWithPhoto >= 10);
    }

    @Test
    @DisplayName("Default recommendations page size does not fetch page-two photos")
    void recommendationsPageTwoFetchesOnlyItsPhotos() throws Exception {
        MvcResult first =
                mockMvc.perform(
                                get("/v1/places/recommendations")
                                        .param("latitude", "-29.3746")
                                        .param("longitude", "-50.8764"))
                        .andExpect(status().isOk())
                        .andReturn();
        JsonNode firstBody = MAPPER.readTree(first.getResponse().getContentAsString());
        Set<String> firstIds = googleIds(firstBody.path("places"));
        assertEquals(5, firstIds.size());
        String token = firstBody.path("nextPageToken").asText();
        assertFalse(token.isBlank());
        Set<String> remaining = seedGoogleIds();
        remaining.removeAll(firstIds);
        remaining.remove(TEST_GOOGLE_ID);
        for (String googleId : remaining) {
            verify(googlePlacesPort, never()).fetchListPhoto("ref-" + googleId);
        }
        org.mockito.Mockito.clearInvocations(googlePlacesPort);
        MvcResult second =
                mockMvc.perform(
                                get("/v1/places/recommendations")
                                        .param("latitude", "-29.3746")
                                        .param("longitude", "-50.8764")
                                        .param("nextPageToken", token))
                        .andExpect(status().isOk())
                        .andReturn();
        Set<String> secondIds =
                googleIds(
                        MAPPER.readTree(second.getResponse().getContentAsString()).path("places"));
        for (String googleId : secondIds) {
            if (TEST_GOOGLE_ID.equals(googleId)) {
                continue;
            }
            verify(googlePlacesPort).fetchListPhoto("ref-" + googleId);
        }
        for (String googleId : firstIds) {
            assertFalse(secondIds.contains(googleId));
            if (!TEST_GOOGLE_ID.equals(googleId)) {
                verify(googlePlacesPort, never()).fetchListPhoto("ref-" + googleId);
            }
        }
    }

    @Test
    @DisplayName("Second recommendations GET serves the stored photo without Google")
    void secondRecommendationsGetServesStoredPhotoWithoutGoogle() throws Exception {
        mockMvc.perform(
                        get("/v1/places/recommendations")
                                .param("latitude", "-29.3746")
                                .param("longitude", "-50.8764")
                                .param("pageSize", "20"))
                .andExpect(status().isOk());
        org.mockito.Mockito.clearInvocations(googlePlacesPort);
        MvcResult second =
                mockMvc.perform(
                                get("/v1/places/recommendations")
                                        .param("latitude", "-29.3746")
                                        .param("longitude", "-50.8764")
                                        .param("pageSize", "20"))
                        .andExpect(status().isOk())
                        .andReturn();
        JsonNode places = MAPPER.readTree(second.getResponse().getContentAsString()).path("places");
        for (JsonNode place : places) {
            if (TEST_GOOGLE_ID.equals(place.path("googlePlaceId").asText())) {
                continue;
            }
            assertEquals("AQID", place.path("photo").asText());
        }
        verify(googlePlacesPort, never()).getPlaceDetailsWithoutPhotos(any());
        verify(googlePlacesPort, never()).fetchListPhoto(any());
    }

    @Test
    @DisplayName("Blank principal photo uses Details reference then list photo")
    void blankPrincipalPhotoUsesDetailsReferenceThenListPhoto() throws Exception {
        mockMvc.perform(
                        get("/v1/places/recommendations")
                                .param("latitude", "-29.3746")
                                .param("longitude", "-50.8764")
                                .param("pageSize", "20"))
                .andExpect(status().isOk());
        String stored =
                jdbcTemplate.queryForObject(
                        "SELECT principal_photo FROM registration.place WHERE google_place_id = ?",
                        String.class,
                        "ChIJsdUuyRc1GZURg7Hy1kfaAeU");
        assertEquals("ref-ChIJsdUuyRc1GZURg7Hy1kfaAeU", stored);
        Integer photos =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place_photos photo JOIN registration.place place ON place.id = photo.place_id WHERE place.google_place_id = ?",
                        Integer.class,
                        "ChIJsdUuyRc1GZURg7Hy1kfaAeU");
        assertNotNull(photos);
        assertTrue(photos >= 1);
        verify(googlePlacesPort).getPlaceDetailsWithoutPhotos("ChIJsdUuyRc1GZURg7Hy1kfaAeU");
        verify(googlePlacesPort).fetchListPhoto("ref-ChIJsdUuyRc1GZURg7Hy1kfaAeU");
    }

    @Test
    @DisplayName("Photo fill failure keeps recommendations at 200")
    void photoFillFailureKeepsRecommendationsOk() throws Exception {
        when(googlePlacesPort.fetchListPhoto(any())).thenThrow(new ListPhotoFetchException());
        mockMvc.perform(
                        get("/v1/places/recommendations")
                                .param("latitude", "-29.3746")
                                .param("longitude", "-50.8764")
                                .param("pageSize", "20"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Details 404 keeps recommendations at 200")
    void detailsNotFoundKeepsRecommendationsOk() throws Exception {
        mockMvc.perform(
                        get("/v1/places/recommendations")
                                .param("latitude", "-29.3746")
                                .param("longitude", "-50.8764")
                                .param("pageSize", "20"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Missing destination keeps recommendations at 200 without Google fill")
    void missingDestinationKeepsRecommendationsOk() throws Exception {
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, google_place_id, address, city, latitude, longitude, origin, visibility, status, ranking, start_recommendation, end_recommendation, principal_photo) "
                        + "VALUES ('Paulista Seed', 'ChIJ-sp-seed', 'Av Paulista', 'Sao Paulo', -23.5614, -46.6559, 'GOOGLE', 'PUBLISHED', TRUE, 1, CURRENT_DATE, CURRENT_DATE + 30, '')");
        mockMvc.perform(
                        get("/v1/places/recommendations")
                                .param("latitude", "-23.5614")
                                .param("longitude", "-46.6559")
                                .param("pageSize", "20"))
                .andExpect(status().isOk());
        verify(googlePlacesPort, never()).getPlaceDetailsWithoutPhotos("ChIJ-sp-seed");
        verify(googlePlacesPort, never()).fetchListPhoto(any());
    }

    @Test
    @DisplayName("Not found and empty photo stamp photo_checked_at and skip retry")
    void notFoundAndEmptyPhotoStampCheckedAtAndSkipRetry() throws Exception {
        mockMvc.perform(
                        get("/v1/places/recommendations")
                                .param("latitude", "-29.3746")
                                .param("longitude", "-50.8764")
                                .param("pageSize", "20"))
                .andExpect(status().isOk());
        assertNotNull(
                jdbcTemplate.queryForObject(
                        "SELECT photo_checked_at FROM registration.place WHERE google_place_id = ?",
                        java.sql.Timestamp.class,
                        TEST_GOOGLE_ID));
        org.mockito.Mockito.clearInvocations(googlePlacesPort);
        mockMvc.perform(
                        get("/v1/places/recommendations")
                                .param("latitude", "-29.3746")
                                .param("longitude", "-50.8764")
                                .param("pageSize", "20"))
                .andExpect(status().isOk());
        verify(googlePlacesPort, never()).getPlaceDetailsWithoutPhotos(TEST_GOOGLE_ID);
    }

    @Test
    @DisplayName("Timeout does not stamp photo_checked_at")
    void timeoutDoesNotStampPhotoCheckedAt() throws Exception {
        when(googlePlacesPort.fetchListPhoto(any()))
                .thenAnswer(
                        invocation -> {
                            Thread.sleep(1500);
                            return PlacePhoto.builder()
                                    .photoReference(invocation.getArgument(0))
                                    .imageBase64("AQID")
                                    .build();
                        });
        mockMvc.perform(
                        get("/v1/places/recommendations")
                                .param("latitude", "-29.3746")
                                .param("longitude", "-50.8764")
                                .param("pageSize", "20"))
                .andExpect(status().isOk());
        assertNull(
                jdbcTemplate.queryForObject(
                        "SELECT photo_checked_at FROM registration.place WHERE google_place_id = ?",
                        java.sql.Timestamp.class,
                        "ChIJsdUuyRc1GZURg7Hy1kfaAeU"));
    }

    @Test
    @DisplayName("Transient photo failure does not stamp and a later GET retries Google")
    void transientPhotoFailureDoesNotStampAndRetries() throws Exception {
        when(googlePlacesPort.fetchListPhoto(any())).thenThrow(new ListPhotoFetchException());
        mockMvc.perform(
                        get("/v1/places/recommendations")
                                .param("latitude", "-29.3746")
                                .param("longitude", "-50.8764")
                                .param("pageSize", "20"))
                .andExpect(status().isOk());
        assertNull(
                jdbcTemplate.queryForObject(
                        "SELECT photo_checked_at FROM registration.place WHERE google_place_id = ?",
                        java.sql.Timestamp.class,
                        "ChIJsdUuyRc1GZURg7Hy1kfaAeU"));
        org.mockito.Mockito.clearInvocations(googlePlacesPort);
        org.mockito.Mockito.doAnswer(
                        invocation ->
                                PlacePhoto.builder()
                                        .photoReference(invocation.getArgument(0))
                                        .imageBase64("AQID")
                                        .build())
                .when(googlePlacesPort)
                .fetchListPhoto(any());
        mockMvc.perform(
                        get("/v1/places/recommendations")
                                .param("latitude", "-29.3746")
                                .param("longitude", "-50.8764")
                                .param("pageSize", "20"))
                .andExpect(status().isOk());
        verify(googlePlacesPort).fetchListPhoto("ref-ChIJsdUuyRc1GZURg7Hy1kfaAeU");
    }

    @Test
    @DisplayName("Details without a photo reference stamps photo_checked_at and skips retry")
    void detailsWithoutPhotoReferenceStampCheckedAtAndSkipRetry() throws Exception {
        when(googlePlacesPort.getPlaceDetailsWithoutPhotos(any()))
                .thenAnswer(
                        invocation ->
                                PlaceDetails.builder()
                                        .googlePlaceId(invocation.getArgument(0))
                                        .principalPhotoReference("")
                                        .build());
        mockMvc.perform(
                        get("/v1/places/recommendations")
                                .param("latitude", "-29.3746")
                                .param("longitude", "-50.8764")
                                .param("pageSize", "20"))
                .andExpect(status().isOk());
        assertNotNull(
                jdbcTemplate.queryForObject(
                        "SELECT photo_checked_at FROM registration.place WHERE google_place_id = ?",
                        java.sql.Timestamp.class,
                        "ChIJsdUuyRc1GZURg7Hy1kfaAeU"));
        org.mockito.Mockito.clearInvocations(googlePlacesPort);
        mockMvc.perform(
                        get("/v1/places/recommendations")
                                .param("latitude", "-29.3746")
                                .param("longitude", "-50.8764")
                                .param("pageSize", "20"))
                .andExpect(status().isOk());
        verify(googlePlacesPort, never())
                .getPlaceDetailsWithoutPhotos("ChIJsdUuyRc1GZURg7Hy1kfaAeU");
    }

    @Test
    @DisplayName("Photo success without bytes stamps photo_checked_at and skips retry")
    void photoWithoutBytesStampsCheckedAtAndSkipRetry() throws Exception {
        when(googlePlacesPort.fetchListPhoto(any()))
                .thenAnswer(
                        invocation ->
                                PlacePhoto.builder()
                                        .photoReference(invocation.getArgument(0))
                                        .imageBase64("")
                                        .build());
        mockMvc.perform(
                        get("/v1/places/recommendations")
                                .param("latitude", "-29.3746")
                                .param("longitude", "-50.8764")
                                .param("pageSize", "20"))
                .andExpect(status().isOk());
        assertNotNull(
                jdbcTemplate.queryForObject(
                        "SELECT photo_checked_at FROM registration.place WHERE google_place_id = ?",
                        java.sql.Timestamp.class,
                        "ChIJsdUuyRc1GZURg7Hy1kfaAeU"));
        org.mockito.Mockito.clearInvocations(googlePlacesPort);
        mockMvc.perform(
                        get("/v1/places/recommendations")
                                .param("latitude", "-29.3746")
                                .param("longitude", "-50.8764")
                                .param("pageSize", "20"))
                .andExpect(status().isOk());
        verify(googlePlacesPort, never()).fetchListPhoto("ref-ChIJsdUuyRc1GZURg7Hy1kfaAeU");
    }

    @Test
    @DisplayName("Exhausted quota keeps recommendations at 200 and skips Google fill")
    void exhaustedQuotaKeepsRecommendationsOkAndSkipsFill() throws Exception {
        Long destinationId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.destination WHERE slug = 'gramado-canela'",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.google_call_usage (destination_id, usage_date, calls) VALUES (?, CURRENT_DATE, ?)",
                destinationId,
                450);
        mockMvc.perform(
                        get("/v1/places/recommendations")
                                .param("latitude", "-29.3746")
                                .param("longitude", "-50.8764")
                                .param("pageSize", "20"))
                .andExpect(status().isOk());
        verify(googlePlacesPort, never())
                .getPlaceDetailsWithoutPhotos("ChIJsdUuyRc1GZURg7Hy1kfaAeU");
        verify(googlePlacesPort, never()).fetchListPhoto(any());
    }

    @Test
    @DisplayName("Each new Details and Photo call consumes destination quota")
    void eachGooglePhotoCallConsumesDestinationQuota() throws Exception {
        mockMvc.perform(
                        get("/v1/places/recommendations")
                                .param("latitude", "-29.3746")
                                .param("longitude", "-50.8764")
                                .param("pageSize", "20"))
                .andExpect(status().isOk());
        Integer calls =
                jdbcTemplate.queryForObject(
                        "SELECT COALESCE(SUM(calls), 0) FROM registration.google_call_usage WHERE usage_date = CURRENT_DATE",
                        Integer.class);
        assertNotNull(calls);
        assertTrue(calls >= 20);
    }

    private Set<String> seedGoogleIds() {
        return new HashSet<>(
                jdbcTemplate.queryForList(
                        "SELECT google_place_id FROM registration.place WHERE google_place_id IS NOT NULL AND status = TRUE",
                        String.class));
    }

    private static Set<String> googleIds(JsonNode places) {
        Set<String> ids = new HashSet<>();
        for (JsonNode place : places) {
            ids.add(place.path("googlePlaceId").asText());
        }
        return ids;
    }
}
