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
import java.sql.Timestamp;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {"voy.places.fallback.timeout-ms=400"})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class MissingListPhotosHttpPostgresTest {

    private static final String TEST_GOOGLE_ID = "ChIJSpaceAdvCanelaTest01";
    private static final String SEED_GOOGLE_ID = "ChIJsdUuyRc1GZURg7Hy1kfaAeU";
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
        stubListPhoto("AQID");
    }

    @Test
    @DisplayName("Recommendations fill missing seed photos for real Google ids")
    void recommendationsFillMissingSeedPhotos() throws Exception {
        JsonNode places = recommendations("20").path("places");
        assertTrue(places.size() >= 11);
        int realWithPhoto = 0;
        for (JsonNode place : places) {
            if (TEST_GOOGLE_ID.equals(place.path("googlePlaceId").asText())) {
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
        JsonNode firstBody = recommendations(null);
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
        Set<String> secondIds = googleIds(recommendationsToken(token).path("places"));
        for (String googleId : secondIds) {
            if (!TEST_GOOGLE_ID.equals(googleId)) {
                verify(googlePlacesPort).fetchListPhoto("ref-" + googleId);
            }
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
        recommendations("20");
        org.mockito.Mockito.clearInvocations(googlePlacesPort);
        JsonNode places = recommendations("20").path("places");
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
        recommendations("20");
        assertEquals(
                "ref-" + SEED_GOOGLE_ID,
                jdbcTemplate.queryForObject(
                        "SELECT principal_photo FROM registration.place WHERE google_place_id = ?",
                        String.class,
                        SEED_GOOGLE_ID));
        Integer photos =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place_photos photo JOIN registration.place place ON place.id = photo.place_id WHERE place.google_place_id = ?",
                        Integer.class,
                        SEED_GOOGLE_ID);
        assertNotNull(photos);
        assertTrue(photos >= 1);
        verify(googlePlacesPort).getPlaceDetailsWithoutPhotos(SEED_GOOGLE_ID);
        verify(googlePlacesPort).fetchListPhoto("ref-" + SEED_GOOGLE_ID);
    }

    @Test
    @DisplayName("Photo fill failure keeps recommendations at 200")
    void photoFillFailureKeepsRecommendationsOk() throws Exception {
        when(googlePlacesPort.fetchListPhoto(any())).thenThrow(new ListPhotoFetchException());
        recommendations("20");
    }

    @Test
    @DisplayName("Details 404 keeps recommendations at 200")
    void detailsNotFoundKeepsRecommendationsOk() throws Exception {
        recommendations("20");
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
        recommendations("20");
        assertNotNull(photoCheckedAt(TEST_GOOGLE_ID));
        org.mockito.Mockito.clearInvocations(googlePlacesPort);
        recommendations("20");
        verify(googlePlacesPort, never()).getPlaceDetailsWithoutPhotos(TEST_GOOGLE_ID);
    }

    @Test
    @Order(Integer.MAX_VALUE)
    @DisplayName("Timeout does not stamp photo_checked_at")
    void timeoutDoesNotStampPhotoCheckedAt() throws Exception {
        when(googlePlacesPort.fetchListPhoto(any()))
                .thenAnswer(
                        invocation -> {
                            try {
                                Thread.sleep(1500);
                            } catch (InterruptedException ex) {
                                Thread.currentThread().interrupt();
                                throw new ListPhotoFetchException(ex);
                            }
                            return listPhoto(invocation.getArgument(0), "AQID");
                        });
        recommendations("20");
        assertNull(photoCheckedAt(SEED_GOOGLE_ID));
    }

    @Test
    @DisplayName("Transient photo failure does not stamp and a later GET retries Google")
    void transientPhotoFailureDoesNotStampAndRetries() throws Exception {
        when(googlePlacesPort.fetchListPhoto(any())).thenThrow(new ListPhotoFetchException());
        recommendations("20");
        assertNull(photoCheckedAt(SEED_GOOGLE_ID));
        org.mockito.Mockito.clearInvocations(googlePlacesPort);
        org.mockito.Mockito.doAnswer(invocation -> listPhoto(invocation.getArgument(0), "AQID"))
                .when(googlePlacesPort)
                .fetchListPhoto(any());
        recommendations("20");
        verify(googlePlacesPort).fetchListPhoto("ref-" + SEED_GOOGLE_ID);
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
        recommendations("20");
        assertNotNull(photoCheckedAt(SEED_GOOGLE_ID));
        org.mockito.Mockito.clearInvocations(googlePlacesPort);
        recommendations("20");
        verify(googlePlacesPort, never()).getPlaceDetailsWithoutPhotos(SEED_GOOGLE_ID);
    }

    @Test
    @DisplayName("Photo success without bytes stamps photo_checked_at and skips retry")
    void photoWithoutBytesStampsCheckedAtAndSkipRetry() throws Exception {
        stubListPhoto("");
        recommendations("20");
        assertNotNull(photoCheckedAt(SEED_GOOGLE_ID));
        org.mockito.Mockito.clearInvocations(googlePlacesPort);
        recommendations("20");
        verify(googlePlacesPort, never()).fetchListPhoto("ref-" + SEED_GOOGLE_ID);
    }

    @Test
    @DisplayName("Exhausted quota keeps recommendations at 200 and skips Google fill")
    void exhaustedQuotaKeepsRecommendationsOkAndSkipsFill() throws Exception {
        exhaustGramadoQuota();
        recommendations("20");
        verify(googlePlacesPort, never()).getPlaceDetailsWithoutPhotos(SEED_GOOGLE_ID);
        verify(googlePlacesPort, never()).fetchListPhoto(any());
    }

    @Test
    @DisplayName("Each new Details and Photo call consumes destination quota")
    void eachGooglePhotoCallConsumesDestinationQuota() throws Exception {
        recommendations("20");
        Integer calls =
                jdbcTemplate.queryForObject(
                        "SELECT COALESCE(SUM(calls), 0) FROM registration.google_call_usage WHERE usage_date = CURRENT_DATE",
                        Integer.class);
        assertNotNull(calls);
        assertTrue(calls >= 20);
    }

    private JsonNode recommendations(String pageSize) throws Exception {
        MockHttpServletRequestBuilder request =
                get("/v1/places/recommendations")
                        .param("latitude", "-29.3746")
                        .param("longitude", "-50.8764");
        if (pageSize != null) {
            request.param("pageSize", pageSize);
        }
        MvcResult result = mockMvc.perform(request).andExpect(status().isOk()).andReturn();
        return MAPPER.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode recommendationsToken(String token) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                get("/v1/places/recommendations")
                                        .param("latitude", "-29.3746")
                                        .param("longitude", "-50.8764")
                                        .param("nextPageToken", token))
                        .andExpect(status().isOk())
                        .andReturn();
        return MAPPER.readTree(result.getResponse().getContentAsString());
    }

    private Timestamp photoCheckedAt(String googlePlaceId) {
        return jdbcTemplate.queryForObject(
                "SELECT photo_checked_at FROM registration.place WHERE google_place_id = ?",
                Timestamp.class,
                googlePlaceId);
    }

    private void stubListPhoto(String imageBase64) {
        when(googlePlacesPort.fetchListPhoto(any()))
                .thenAnswer(invocation -> listPhoto(invocation.getArgument(0), imageBase64));
    }

    private static PlacePhoto listPhoto(String reference, String imageBase64) {
        return PlacePhoto.builder().photoReference(reference).imageBase64(imageBase64).build();
    }

    private void exhaustGramadoQuota() {
        Long destinationId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.destination WHERE slug = 'gramado-canela'",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.google_call_usage (destination_id, usage_date, calls) VALUES (?, CURRENT_DATE, ?)",
                destinationId,
                450);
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
