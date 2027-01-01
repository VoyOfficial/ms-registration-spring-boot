package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceDetails;
import br.voy.domain.entity.PlacePhoto;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.exception.googlePlaces.ListPhotoFetchException;
import br.voy.domain.exception.googlePlaces.PlaceDetailsNotFoundApiClientException;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(properties = {"voy.places.fallback.timeout-ms=400"})
@AutoConfigureMockMvc
class MissingListPhotosDiscoverHttpPostgresTest extends NearbyV2HttpPostgresFixture {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @BeforeEach
    void resetDiscoverPhotos() {
        jdbcTemplate.update("DELETE FROM registration.place_photos");
        jdbcTemplate.update(
                "UPDATE registration.place SET photo_checked_at = NULL WHERE google_place_id LIKE 'ChIJ-disc-%' OR google_place_id IS NULL");
        jdbcTemplate.update("DELETE FROM registration.google_call_usage");
        when(googlePlacesPort.getPlaceDetailsWithoutPhotos(any()))
                .thenAnswer(
                        invocation -> {
                            String googleId = invocation.getArgument(0);
                            if (googleId != null && googleId.startsWith("ChIJ-missing-")) {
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
    @DisplayName("Discover fills current-page rows missing a banner")
    void discoverFillsCurrentPageRowsMissingBanner() throws Exception {
        insertGooglePlace("Disc Fill", "ChIJ-disc-fill", -29.401, -50.901, "seed-ref");
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.401")
                                .param("longitude", "-50.901")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.places[?(@.name=='Disc Fill')].photo").value("AQID"));
        verify(googlePlacesPort).fetchListPhoto("seed-ref");
    }

    @Test
    @DisplayName("Discover fill follows the current page only")
    void photoFillFollowsCurrentPageOnly() throws Exception {
        for (int i = 0; i < 21; i++) {
            insertGooglePlace(
                    "Paged Disc " + i,
                    "ChIJ-disc-page-" + i,
                    -29.410 - (i * 0.0001),
                    -50.910,
                    "page-ref-" + i);
        }
        MvcResult first =
                mockMvc.perform(
                                get("/v1/places/discover")
                                        .param("latitude", "-29.410")
                                        .param("longitude", "-50.910")
                                        .param("radius", "1500"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.places.length()").value(20))
                        .andReturn();
        verify(googlePlacesPort, never()).fetchListPhoto("page-ref-20");
        String token =
                MAPPER.readTree(first.getResponse().getContentAsString())
                        .path("nextPageToken")
                        .asText();
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.410")
                                .param("longitude", "-50.910")
                                .param("radius", "1500")
                                .param("nextPageToken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.places[?(@.name=='Paged Disc 20')].photo").value("AQID"));
        verify(googlePlacesPort).fetchListPhoto("page-ref-20");
    }

    @Test
    @DisplayName("Second discover GET serves the stored photo without Google")
    void secondDiscoverGetServesStoredPhotoWithoutGoogle() throws Exception {
        insertGooglePlace("Disc Stored", "ChIJ-disc-stored", -29.421, -50.921, "stored-ref");
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.421")
                                .param("longitude", "-50.921")
                                .param("radius", "800"))
                .andExpect(status().isOk());
        org.mockito.Mockito.clearInvocations(googlePlacesPort);
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.421")
                                .param("longitude", "-50.921")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.places[?(@.name=='Disc Stored')].photo").value("AQID"));
        verify(googlePlacesPort, never()).fetchListPhoto("stored-ref");
        verify(googlePlacesPort, never()).getPlaceDetailsWithoutPhotos("ChIJ-disc-stored");
    }

    @Test
    @DisplayName("Own-base row without Google id stays 200 without a photo")
    void ownBaseRowWithoutGoogleIdStaysOkWithoutPhoto() throws Exception {
        insertPlace("Own Base No Photo", -29.431, -50.931, true, false, 0.9);
        MvcResult result =
                mockMvc.perform(
                                get("/v1/places/discover")
                                        .param("latitude", "-29.431")
                                        .param("longitude", "-50.931")
                                        .param("radius", "800"))
                        .andExpect(status().isOk())
                        .andReturn();
        JsonNode places = MAPPER.readTree(result.getResponse().getContentAsString()).path("places");
        boolean found = false;
        for (JsonNode place : places) {
            if ("Own Base No Photo".equals(place.path("name").asText())) {
                found = true;
                assertTrue(
                        place.path("photo").isMissingNode()
                                || place.path("photo").asText("").isBlank());
            }
        }
        assertTrue(found);
        verify(googlePlacesPort, never()).getPlaceDetailsWithoutPhotos(any());
    }

    @Test
    @DisplayName("Discover photo fill failure keeps 200")
    void photoFillFailureKeepsDiscoverOk() throws Exception {
        insertGooglePlace("Disc Fail", "ChIJ-disc-fail", -29.441, -50.941, "fail-ref");
        when(googlePlacesPort.fetchListPhoto("fail-ref")).thenThrow(new ListPhotoFetchException());
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.441")
                                .param("longitude", "-50.941")
                                .param("radius", "800"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Discover Details 404 stamps photo_checked_at and skips retry")
    void discoverNotFoundStampsCheckedAtAndSkipRetry() throws Exception {
        insertGooglePlace("Disc Missing", "ChIJ-missing-1", -29.451, -50.951, "");
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.451")
                                .param("longitude", "-50.951")
                                .param("radius", "800"))
                .andExpect(status().isOk());
        assertNotNull(
                jdbcTemplate.queryForObject(
                        "SELECT photo_checked_at FROM registration.place WHERE google_place_id = ?",
                        java.sql.Timestamp.class,
                        "ChIJ-missing-1"));
        org.mockito.Mockito.clearInvocations(googlePlacesPort);
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.451")
                                .param("longitude", "-50.951")
                                .param("radius", "800"))
                .andExpect(status().isOk());
        verify(googlePlacesPort, never()).getPlaceDetailsWithoutPhotos("ChIJ-missing-1");
    }

    @Test
    @DisplayName("Discover transient photo failure does not stamp and a later GET retries")
    void discoverTransientPhotoFailureDoesNotStampAndRetries() throws Exception {
        insertGooglePlace(
                "Disc Transient", "ChIJ-disc-transient", -29.481, -50.981, "transient-ref");
        when(googlePlacesPort.fetchListPhoto("transient-ref"))
                .thenThrow(new ListPhotoFetchException());
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.481")
                                .param("longitude", "-50.981")
                                .param("radius", "800"))
                .andExpect(status().isOk());
        assertNull(
                jdbcTemplate.queryForObject(
                        "SELECT photo_checked_at FROM registration.place WHERE google_place_id = ?",
                        java.sql.Timestamp.class,
                        "ChIJ-disc-transient"));
        org.mockito.Mockito.clearInvocations(googlePlacesPort);
        org.mockito.Mockito.doReturn(
                        PlacePhoto.builder()
                                .photoReference("transient-ref")
                                .imageBase64("AQID")
                                .build())
                .when(googlePlacesPort)
                .fetchListPhoto("transient-ref");
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.481")
                                .param("longitude", "-50.981")
                                .param("radius", "800"))
                .andExpect(status().isOk());
        verify(googlePlacesPort).fetchListPhoto("transient-ref");
    }

    @Test
    @DisplayName("Discover Details without a photo reference stamps and skips retry")
    void discoverDetailsWithoutPhotoReferenceStampCheckedAtAndSkipRetry() throws Exception {
        insertGooglePlace("Disc No Ref", "ChIJ-disc-noref", -29.491, -50.991, "");
        when(googlePlacesPort.getPlaceDetailsWithoutPhotos("ChIJ-disc-noref"))
                .thenReturn(
                        PlaceDetails.builder()
                                .googlePlaceId("ChIJ-disc-noref")
                                .principalPhotoReference("")
                                .build());
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.491")
                                .param("longitude", "-50.991")
                                .param("radius", "800"))
                .andExpect(status().isOk());
        assertNotNull(
                jdbcTemplate.queryForObject(
                        "SELECT photo_checked_at FROM registration.place WHERE google_place_id = ?",
                        java.sql.Timestamp.class,
                        "ChIJ-disc-noref"));
        org.mockito.Mockito.clearInvocations(googlePlacesPort);
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.491")
                                .param("longitude", "-50.991")
                                .param("radius", "800"))
                .andExpect(status().isOk());
        verify(googlePlacesPort, never()).getPlaceDetailsWithoutPhotos("ChIJ-disc-noref");
    }

    @Test
    @DisplayName("Discover Photo without bytes stamps and skips retry")
    void discoverPhotoWithoutBytesStampsCheckedAtAndSkipRetry() throws Exception {
        insertGooglePlace("Disc Empty Photo", "ChIJ-disc-empty", -29.501, -51.001, "empty-ref");
        when(googlePlacesPort.fetchListPhoto("empty-ref"))
                .thenReturn(
                        PlacePhoto.builder().photoReference("empty-ref").imageBase64("").build());
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.501")
                                .param("longitude", "-51.001")
                                .param("radius", "800"))
                .andExpect(status().isOk());
        assertNotNull(
                jdbcTemplate.queryForObject(
                        "SELECT photo_checked_at FROM registration.place WHERE google_place_id = ?",
                        java.sql.Timestamp.class,
                        "ChIJ-disc-empty"));
        org.mockito.Mockito.clearInvocations(googlePlacesPort);
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.501")
                                .param("longitude", "-51.001")
                                .param("radius", "800"))
                .andExpect(status().isOk());
        verify(googlePlacesPort, never()).fetchListPhoto("empty-ref");
    }

    @Test
    @DisplayName("Discover timeout does not stamp photo_checked_at")
    void discoverTimeoutDoesNotStampPhotoCheckedAt() throws Exception {
        insertGooglePlace("Disc Timeout", "ChIJ-disc-timeout", -29.511, -51.011, "timeout-ref");
        when(googlePlacesPort.fetchListPhoto("timeout-ref"))
                .thenAnswer(
                        invocation -> {
                            Thread.sleep(1500);
                            return PlacePhoto.builder()
                                    .photoReference("timeout-ref")
                                    .imageBase64("AQID")
                                    .build();
                        });
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.511")
                                .param("longitude", "-51.011")
                                .param("radius", "800"))
                .andExpect(status().isOk());
        assertNull(
                jdbcTemplate.queryForObject(
                        "SELECT photo_checked_at FROM registration.place WHERE google_place_id = ?",
                        java.sql.Timestamp.class,
                        "ChIJ-disc-timeout"));
    }

    @Test
    @DisplayName("Exhausted quota skips new discover photo fill")
    void exhaustedQuotaSkipsPhotoFill() throws Exception {
        insertGooglePlace("Disc Quota", "ChIJ-disc-quota", -29.461, -50.961, "quota-ref");
        Long destinationId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.destination WHERE slug = 'gramado-canela'",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.google_call_usage (destination_id, usage_date, calls) VALUES (?, CURRENT_DATE, ?)",
                destinationId,
                450);
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.461")
                                .param("longitude", "-50.961")
                                .param("radius", "800"))
                .andExpect(status().isOk());
        verify(googlePlacesPort, never()).fetchListPhoto("quota-ref");
    }

    @Test
    @DisplayName("Last-resort photo does not consume extra quota")
    void lastResortPhotoDoesNotConsumeExtraQuota() throws Exception {
        stampCoverage();
        insertPlace("Local Quota Base", -29.471, -50.971, true, false, 0.9);
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .name("Last Resort Photo")
                                                .googlePlaceId("ChIJ-disc-last")
                                                .principalPhoto("last-ref")
                                                .latitude(-29.471)
                                                .longitude(-50.971)
                                                .visibility(PlaceVisibility.PUBLISHED)
                                                .build()),
                                null));
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.471")
                                .param("longitude", "-50.971")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[?(@.name=='Last Resort Photo')].photo").value("AQID"));
        Integer calls =
                jdbcTemplate.queryForObject(
                        "SELECT COALESCE(SUM(calls), 0) FROM registration.google_call_usage WHERE usage_date = CURRENT_DATE",
                        Integer.class);
        assertEquals(1, calls);
        verify(googlePlacesPort).fetchListPhoto("last-ref");
    }

    private long insertGooglePlace(
            String name, String googlePlaceId, double lat, double lon, String principalPhoto) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO registration.place "
                        + "(name, google_place_id, address, latitude, longitude, origin, visibility, principal_photo, destination_id) "
                        + "VALUES (?, ?, 'Rua', ?, ?, 'GOOGLE', 'PUBLISHED', ?, "
                        + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela')) RETURNING id",
                Long.class,
                name,
                googlePlaceId,
                lat,
                lon,
                principalPhoto);
    }
}
