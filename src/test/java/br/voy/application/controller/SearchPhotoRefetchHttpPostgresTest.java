package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlacePhoto;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.repository.PlaceRepository;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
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
class SearchPhotoRefetchHttpPostgresTest {

    private static final double SAO_PAULO_LATITUDE = -23.5614;
    private static final double SAO_PAULO_LONGITUDE = -46.6559;
    private static final String SEED_PHOTO = "AQIDBAU=";

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private PlaceRepository placeRepository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private ObjectMapper objectMapper;

    @MockBean private GooglePlacesPort googlePlacesPort;

    @BeforeEach
    void cleanAndStub() {
        jdbcTemplate.update(
                "DELETE FROM registration.place_photos WHERE place_id IN (SELECT id FROM registration.place WHERE google_place_id LIKE 'sp92-%')");
        jdbcTemplate.update(
                "DELETE FROM registration.place_source_link WHERE place_id IN (SELECT id FROM registration.place WHERE google_place_id LIKE 'sp92-%')");
        jdbcTemplate.update("DELETE FROM registration.place WHERE google_place_id LIKE 'sp92-%'");
        when(googlePlacesPort.textSearchWithoutPhotos(any(), any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(), null));
        when(googlePlacesPort.textSearch(any(), any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(), null));
    }

    @Test
    @DisplayName("Full local restaurant page skips Google and photo download")
    void fullLocalRestaurantPageSkipsGoogleAndPhotoDownload() throws Exception {
        seedRestaurants(20, true);

        JsonNode first = search("restaurante");
        assertEquals(20, first.path("places").size());
        assertPhotoPayload(first);
        verify(googlePlacesPort, never()).textSearch(any(), any(), anyInt(), any(), any());
        verify(googlePlacesPort, never())
                .textSearchWithoutPhotos(any(), any(), anyInt(), any(), any());
        verify(googlePlacesPort, never()).fetchListPhoto(anyString());

        JsonNode second = search("restaurante");
        assertEquals(20, second.path("places").size());
        assertEquals(
                first.path("places").get(0).path("photo").asText(),
                second.path("places").get(0).path("photo").asText());
        verify(googlePlacesPort, never()).textSearch(any(), any(), anyInt(), any(), any());
        verify(googlePlacesPort, never())
                .textSearchWithoutPhotos(any(), any(), anyInt(), any(), any());
        verify(googlePlacesPort, never()).fetchListPhoto(anyString());
    }

    @Test
    @DisplayName("Incomplete local page uses text search without photos and hydrates stored hits")
    void incompletePageHydratesStoredGoogleHit() throws Exception {
        // cenary
        Place stored = seedRestaurant("sp92-stored", "Catalog House", true);
        Place googleHit =
                Place.builder()
                        .googlePlaceId("sp92-stored")
                        .name("Catalog House")
                        .googleTypes("restaurant")
                        .rating(4.2f)
                        .userRatingsTotal(10)
                        .latitude(SAO_PAULO_LATITUDE)
                        .longitude(SAO_PAULO_LONGITUDE)
                        .principalPhoto("ref-sp92-stored")
                        .photos(List.of())
                        .build();
        when(googlePlacesPort.textSearchWithoutPhotos(
                        eq("HydrateHit"), any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(googleHit), null));

        // action
        JsonNode body = search("HydrateHit");

        // validation
        assertEquals(1, body.path("places").size());
        assertEquals(stored.getId().longValue(), body.path("places").get(0).path("id").asLong());
        assertEquals(SEED_PHOTO, body.path("places").get(0).path("photo").asText());
        verify(googlePlacesPort)
                .textSearchWithoutPhotos(eq("HydrateHit"), any(), anyInt(), any(), any());
        verify(googlePlacesPort, never()).textSearch(any(), any(), anyInt(), any(), any());
        verify(googlePlacesPort, never()).fetchListPhoto(anyString());
    }

    @Test
    @DisplayName("Photo download stays on the current page and skips a stored reference")
    void pagePhotoBudgetPersistsOnceAndSkipsOffPageHits() throws Exception {
        // cenary
        List<Place> googlePlaces = new ArrayList<>();
        for (int index = 0; index < 21; index++) {
            googlePlaces.add(googleHit("sp92-g-" + index, "Google House " + index, index));
        }
        when(googlePlacesPort.textSearchWithoutPhotos(
                        eq("GoogleHouse"), any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(googlePlaces, null));
        when(googlePlacesPort.fetchListPhoto(anyString()))
                .thenAnswer(
                        invocation ->
                                PlacePhoto.builder()
                                        .photoReference(invocation.getArgument(0))
                                        .imageBase64(SEED_PHOTO)
                                        .build());

        // action
        JsonNode first = search("GoogleHouse");

        // validation
        assertEquals(20, first.path("places").size());
        assertPhotoPayload(first);
        verify(googlePlacesPort, never()).fetchListPhoto("ref-sp92-g-20");
        Integer photoRows =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place_photos photo JOIN registration.place place ON place.id = photo.place_id WHERE place.google_place_id LIKE 'sp92-g-%'",
                        Integer.class);
        assertEquals(20, photoRows);

        org.mockito.Mockito.clearInvocations(googlePlacesPort);

        // action
        JsonNode second = search("GoogleHouse");

        // validation
        assertEquals(20, second.path("places").size());
        Integer photoRowsAfter =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place_photos photo JOIN registration.place place ON place.id = photo.place_id WHERE place.google_place_id LIKE 'sp92-g-%'",
                        Integer.class);
        assertEquals(20, photoRowsAfter);
        verify(googlePlacesPort, never()).fetchListPhoto(anyString());
    }

    private JsonNode search(String place) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/v1/places/search")
                                        .param("place", place)
                                        .param("latitude", String.valueOf(SAO_PAULO_LATITUDE))
                                        .param("longitude", String.valueOf(SAO_PAULO_LONGITUDE))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{}"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.places").isArray())
                        .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private void seedRestaurants(int count, boolean withPhoto) {
        for (int index = 0; index < count; index++) {
            seedRestaurant("sp92-r-" + index, "House " + index, withPhoto);
        }
    }

    private Place seedRestaurant(String googlePlaceId, String name, boolean withPhoto) {
        Place saved =
                placeRepository.savePlace(
                        Place.builder()
                                .googlePlaceId(googlePlaceId)
                                .name(name)
                                .address(name)
                                .city("Sao Paulo")
                                .rating(4.1f)
                                .userRatingsTotal(12)
                                .latitude(SAO_PAULO_LATITUDE + 0.001)
                                .longitude(SAO_PAULO_LONGITUDE + 0.001)
                                .googleTypes("restaurant")
                                .principalPhoto("ref-" + googlePlaceId)
                                .photos(List.of())
                                .build());
        if (withPhoto) {
            placeRepository.savePlacePhoto(
                    saved.getId(),
                    PlacePhoto.builder()
                            .photoReference("ref-" + googlePlaceId)
                            .imageBase64(SEED_PHOTO)
                            .build());
        }
        return saved;
    }

    private Place googleHit(String googlePlaceId, String name, int index) {
        return Place.builder()
                .googlePlaceId(googlePlaceId)
                .name(name)
                .googleTypes("restaurant")
                .rating(4.0f)
                .userRatingsTotal(8)
                .latitude(SAO_PAULO_LATITUDE + (index * 0.0001))
                .longitude(SAO_PAULO_LONGITUDE)
                .principalPhoto("ref-" + googlePlaceId)
                .photos(List.of())
                .build();
    }

    private void assertPhotoPayload(JsonNode body) {
        for (JsonNode place : body.path("places")) {
            String photo = place.path("photo").asText();
            assertTrue(photo.matches("^[A-Za-z0-9+/=]+$"));
            assertFalse(photo.contains("key="));
            assertTrue(place.path("photos").isMissingNode() || place.path("photos").isNull());
        }
    }
}
