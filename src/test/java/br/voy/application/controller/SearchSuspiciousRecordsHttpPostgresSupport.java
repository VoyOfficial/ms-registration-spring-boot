package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.Place;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

abstract class SearchSuspiciousRecordsHttpPostgresSupport extends NearbyV2HttpPostgresFixture {

    static final double LATITUDE = -29.3746;
    static final double LONGITUDE = -50.8764;

    @Autowired ObjectMapper objectMapper;

    JsonNode search(String place, String ordination, String nextPageToken) throws Exception {
        return searchBody(place, nextPageToken, ordination).path("places");
    }

    JsonNode searchBody(String place, String nextPageToken) throws Exception {
        return searchBody(place, nextPageToken, null);
    }

    JsonNode searchBody(String place, String nextPageToken, String ordination) throws Exception {
        var request =
                post("/v1/places/search")
                        .param("place", place)
                        .param("latitude", String.valueOf(LATITUDE))
                        .param("longitude", String.valueOf(LONGITUDE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                ordination == null
                                        ? "{}"
                                        : "{\"ordination\":\"" + ordination + "\"}");
        if (nextPageToken != null && !nextPageToken.isBlank()) {
            request.param("nextPageToken", nextPageToken);
        }
        MvcResult result = mockMvc.perform(request).andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    static String requireToken(JsonNode body) {
        String token = body.path("nextPageToken").asText();
        assertTrue(token != null && !token.isBlank() && !"null".equals(token));
        return token;
    }

    static Place googleCafe(
            String googlePlaceId,
            String name,
            float rating,
            int userRatingsTotal,
            double latitude) {
        return Place.builder()
                .googlePlaceId(googlePlaceId)
                .name(name)
                .rating(rating)
                .userRatingsTotal(userRatingsTotal)
                .latitude(latitude)
                .longitude(LONGITUDE)
                .googleTypes("cafe")
                .address("Rua")
                .build();
    }

    Long insertLocalSearchPlace(String name, double latitude, double longitude) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO registration.place "
                        + "(name, address, city, latitude, longitude, rating, userratingstotal, google_place_id, google_types, origin, visibility, merged_into_id, permanently_closed) "
                        + "VALUES (?, 'Rua', 'Gramado', ?, ?, 4.0, 20, NULL, 'cafe,restaurant', 'OSM', 'PUBLISHED', NULL, FALSE) RETURNING id",
                Long.class,
                name,
                latitude,
                longitude);
    }

    Long insertSearchPlace(
            String googlePlaceId,
            String name,
            float rating,
            int userRatingsTotal,
            double latitude,
            double longitude,
            String visibility,
            Long mergedIntoId,
            boolean permanentlyClosed) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO registration.place "
                        + "(name, address, city, latitude, longitude, rating, userratingstotal, google_place_id, google_types, origin, visibility, merged_into_id, permanently_closed) "
                        + "VALUES (?, 'Rua', 'Gramado', ?, ?, ?, ?, ?, 'cafe,restaurant', 'GOOGLE', ?, ?, ?) RETURNING id",
                Long.class,
                name,
                latitude,
                longitude,
                rating,
                userRatingsTotal,
                googlePlaceId,
                visibility,
                mergedIntoId,
                permanentlyClosed);
    }

    static List<String> names(JsonNode places) {
        List<String> names = new ArrayList<>();
        places.forEach(place -> names.add(place.path("name").asText()));
        return names;
    }

    static List<String> ids(JsonNode places) {
        List<String> ids = new ArrayList<>();
        places.forEach(place -> ids.add(place.path("googlePlaceId").asText()));
        return ids;
    }

    static List<Long> internalIds(JsonNode places) {
        List<Long> ids = new ArrayList<>();
        places.forEach(place -> ids.add(place.path("id").asLong()));
        return ids;
    }
}
