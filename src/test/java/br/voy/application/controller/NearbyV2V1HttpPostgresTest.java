package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlacePhoto;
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
class NearbyV2V1HttpPostgresTest extends NearbyV2HttpPostgresFixture {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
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
    @DisplayName("V1 nearby excludes a CLOSED_PERMANENTLY Google row that has photos")
    void closedGoogleRowWithPhotosIsExcluded() throws Exception {
        stubClosedGooglePlace(
                "Closed Photo Place", "ChIJ-v1-closed-photo", -29.210, -50.710, "closed-ref", null);
        assertClosedExcluded("Closed Photo Place", "ChIJ-v1-closed-photo", -29.210, -50.710, null);
    }

    @Test
    @DisplayName("A typed V1 request still excludes a closed Google row after type merge")
    void typedV1RequestKeepsClosedPlaceExcluded() throws Exception {
        stubClosedGooglePlace(
                "Closed Typed Cafe",
                "ChIJ-v1-closed-typed",
                -29.220,
                -50.720,
                "typed-ref",
                "lodging");
        assertClosedExcluded("Closed Typed Cafe", "ChIJ-v1-closed-typed", -29.220, -50.720, "cafe");
    }

    @Test
    @DisplayName("V1 page 2 drops a pending Google id that now sits on a merged row")
    void v1PageTwoSkipsMergedPendingGoogleId() throws Exception {
        for (int i = 0; i < 19; i++) {
            insertPlace(
                    "V1 Pending Base " + i, -29.250 + (i * 0.0001), -50.750, false, false, null);
        }
        Place firstGoogle =
                Place.builder()
                        .name("V1 Pending Shown")
                        .googlePlaceId("ChIJ-v1-pending-shown")
                        .latitude(-29.250)
                        .longitude(-50.750)
                        .googleTypes("cafe")
                        .category("cafe")
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
        Place secondGoogle =
                Place.builder()
                        .name("V1 Pending Merged")
                        .googlePlaceId("ChIJ-v1-pending-merged")
                        .latitude(-29.2501)
                        .longitude(-50.750)
                        .googleTypes("cafe")
                        .category("cafe")
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
        when(googlePlacesPort.getNearbyPlaces(any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(firstGoogle, secondGoogle), null));

        MvcResult first =
                mockMvc.perform(
                                get("/v1/places")
                                        .param("latitude", "-29.250")
                                        .param("longitude", "-50.750")
                                        .param("radius", "800"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.nextPageToken").isNotEmpty())
                        .andReturn();
        String token =
                com.jayway.jsonpath.JsonPath.read(
                        first.getResponse().getContentAsString(), "$.nextPageToken");
        Long survivor =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.place WHERE google_place_id = 'ChIJ-v1-pending-shown'",
                        Long.class);
        jdbcTemplate.update(
                "UPDATE registration.place SET merged_into_id = ? WHERE google_place_id = 'ChIJ-v1-pending-merged'",
                survivor);
        when(googlePlacesPort.getNearbyPlaces(any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(), null));

        mockMvc.perform(
                        get("/v1/places")
                                .param("latitude", "-29.250")
                                .param("longitude", "-50.750")
                                .param("radius", "800")
                                .param("nextPageToken", token))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(
                                        org.hamcrest.Matchers.not(
                                                org.hamcrest.Matchers.hasItem(
                                                        "V1 Pending Merged"))));
    }

    @Test
    @DisplayName("V1 page 2 drops a pending Google id that is now unpublished")
    void v1PageTwoSkipsHiddenPendingGoogleId() throws Exception {
        for (int i = 0; i < 19; i++) {
            insertPlace("V1 Hidden Base " + i, -29.260 + (i * 0.0001), -50.760, false, false, null);
        }
        Place firstGoogle =
                Place.builder()
                        .name("V1 Hidden Shown")
                        .googlePlaceId("ChIJ-v1-pending-hidden-shown")
                        .latitude(-29.260)
                        .longitude(-50.760)
                        .googleTypes("cafe")
                        .category("cafe")
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
        Place secondGoogle =
                Place.builder()
                        .name("V1 Pending Hidden")
                        .googlePlaceId("ChIJ-v1-pending-hidden")
                        .latitude(-29.2601)
                        .longitude(-50.760)
                        .googleTypes("cafe")
                        .category("cafe")
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
        when(googlePlacesPort.getNearbyPlaces(any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(firstGoogle, secondGoogle), null));

        MvcResult first =
                mockMvc.perform(
                                get("/v1/places")
                                        .param("latitude", "-29.260")
                                        .param("longitude", "-50.760")
                                        .param("radius", "800"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.nextPageToken").isNotEmpty())
                        .andReturn();
        String token =
                com.jayway.jsonpath.JsonPath.read(
                        first.getResponse().getContentAsString(), "$.nextPageToken");
        jdbcTemplate.update(
                "UPDATE registration.place SET visibility = 'PENDING_REVIEW' WHERE google_place_id = 'ChIJ-v1-pending-hidden'");
        when(googlePlacesPort.getNearbyPlaces(any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(), null));

        mockMvc.perform(
                        get("/v1/places")
                                .param("latitude", "-29.260")
                                .param("longitude", "-50.760")
                                .param("radius", "800")
                                .param("nextPageToken", token))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(
                                        org.hamcrest.Matchers.not(
                                                org.hamcrest.Matchers.hasItem(
                                                        "V1 Pending Hidden"))));
    }

    private void stubClosedGooglePlace(
            String name,
            String googlePlaceId,
            double lat,
            double lon,
            String photoRef,
            String googleTypes) {
        Place closed =
                Place.builder()
                        .name(name)
                        .googlePlaceId(googlePlaceId)
                        .latitude(lat)
                        .longitude(lon)
                        .googleTypes(googleTypes)
                        .permanentlyClosed(true)
                        .principalPhoto(photoRef)
                        .photos(
                                List.of(
                                        PlacePhoto.builder()
                                                .photoReference(photoRef)
                                                .imageBase64("Y2xvc2Vk")
                                                .build()))
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
        NearbyPlaces googlePage = new NearbyPlaces(List.of(closed), null);
        when(googlePlacesPort.getNearbyPlaces(any(), anyInt(), any(), any()))
                .thenReturn(googlePage);
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(googlePage);
    }

    private void assertClosedExcluded(
            String name, String googlePlaceId, double lat, double lon, String placeType)
            throws Exception {
        var request =
                get("/v1/places")
                        .param("latitude", String.valueOf(lat))
                        .param("longitude", String.valueOf(lon))
                        .param("radius", "800");
        if (placeType != null) {
            request = request.param("placeType", placeType);
        }
        mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(
                                        org.hamcrest.Matchers.not(
                                                org.hamcrest.Matchers.hasItem(name))));
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = ? AND (permanently_closed IS NULL OR permanently_closed = false)",
                        Integer.class,
                        googlePlaceId));
    }
}
