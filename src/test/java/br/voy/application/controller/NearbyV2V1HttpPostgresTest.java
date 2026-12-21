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
        Place closed =
                Place.builder()
                        .name("Closed Photo Place")
                        .googlePlaceId("ChIJ-v1-closed-photo")
                        .latitude(-29.210)
                        .longitude(-50.710)
                        .permanentlyClosed(true)
                        .principalPhoto("closed-ref")
                        .photos(
                                List.of(
                                        PlacePhoto.builder()
                                                .photoReference("closed-ref")
                                                .imageBase64("Y2xvc2Vk")
                                                .build()))
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
        NearbyPlaces googlePage = new NearbyPlaces(List.of(closed), null);
        when(googlePlacesPort.getNearbyPlaces(any(), anyInt(), any(), any()))
                .thenReturn(googlePage);
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(googlePage);

        mockMvc.perform(
                        get("/v1/places")
                                .param("latitude", "-29.210")
                                .param("longitude", "-50.710")
                                .param("radius", "800"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(
                                        org.hamcrest.Matchers.not(
                                                org.hamcrest.Matchers.hasItem(
                                                        "Closed Photo Place"))));
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = 'ChIJ-v1-closed-photo' AND (permanently_closed IS NULL OR permanently_closed = false)",
                        Integer.class));
    }

    @Test
    @DisplayName("A typed V1 request still excludes a closed Google row after type merge")
    void typedV1RequestKeepsClosedPlaceExcluded() throws Exception {
        Place closed =
                Place.builder()
                        .name("Closed Typed Cafe")
                        .googlePlaceId("ChIJ-v1-closed-typed")
                        .latitude(-29.220)
                        .longitude(-50.720)
                        .googleTypes("lodging")
                        .permanentlyClosed(true)
                        .principalPhoto("typed-ref")
                        .photos(
                                List.of(
                                        PlacePhoto.builder()
                                                .photoReference("typed-ref")
                                                .imageBase64("dHlwZWQ=")
                                                .build()))
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
        NearbyPlaces googlePage = new NearbyPlaces(List.of(closed), null);
        when(googlePlacesPort.getNearbyPlaces(any(), anyInt(), any(), any()))
                .thenReturn(googlePage);

        mockMvc.perform(
                        get("/v1/places")
                                .param("latitude", "-29.220")
                                .param("longitude", "-50.720")
                                .param("radius", "800")
                                .param("placeType", "cafe"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.places[*].name")
                                .value(
                                        org.hamcrest.Matchers.not(
                                                org.hamcrest.Matchers.hasItem(
                                                        "Closed Typed Cafe"))));
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = 'ChIJ-v1-closed-typed' AND (permanently_closed IS NULL OR permanently_closed = false)",
                        Integer.class));
    }
}
