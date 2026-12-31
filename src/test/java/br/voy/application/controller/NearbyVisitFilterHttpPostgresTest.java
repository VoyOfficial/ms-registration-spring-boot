package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class NearbyVisitFilterHttpPostgresTest extends NearbyV2HttpPostgresFixture {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Test
    @DisplayName("Nearby V1 drops hotel and city rows and keeps distance order")
    void nearbyDropsNonVisitAndKeepsDistanceOrder() throws Exception {
        insertTyped("Near Cafe", -29.3781, -50.8751, "cafe", "cafe", "Gramado");
        insertTyped("Far Cafe", -29.385, -50.882, "cafe", "cafe", "Gramado");
        insertTyped(
                "Fsq Nearby Chicken",
                -29.3783,
                -50.8753,
                "Dining and Drinking > Restaurant > Fried Chicken Joint",
                null,
                "Gramado");
        insertTyped("Hotel Nearby", -29.3780, -50.8750, "lodging", "lodging", "Gramado");
        insertTyped("Gramado", -29.3782, -50.8752, "locality", "locality", "Gramado");
        insertTyped("Sao Paulo Centro", -29.37815, -50.87515, "cafe", "cafe", "Sao Paulo Centro");
        insertTyped("Untyped Nearby", -29.37816, -50.87516, null, null, "Gramado");
        insertTyped("Outside Five Km", -29.430, -50.875, "cafe", "cafe", "Gramado");

        MvcResult result =
                mockMvc.perform(
                                get("/v1/places")
                                        .param("latitude", "-29.378")
                                        .param("longitude", "-50.875"))
                        .andExpect(status().isOk())
                        .andReturn();
        String body = result.getResponse().getContentAsString();

        assertTrue(body.contains("Near Cafe"));
        assertTrue(body.contains("Far Cafe"));
        assertTrue(body.contains("Fsq Nearby Chicken"));
        assertTrue(body.indexOf("Near Cafe") < body.indexOf("Far Cafe"));
        assertFalse(body.contains("Hotel Nearby"));
        assertFalse(body.contains("\"name\":\"Gramado\""));
        assertFalse(body.contains("Sao Paulo Centro"));
        assertFalse(body.contains("Untyped Nearby"));
        assertFalse(body.contains("Outside Five Km"));

        mockMvc.perform(
                        get("/v1/places")
                                .param("latitude", "-29.378")
                                .param("longitude", "-50.875")
                                .param("nextPageToken", "not-a-token"))
                .andExpect(status().isBadRequest());

        MvcResult typed =
                mockMvc.perform(
                                get("/v1/places")
                                        .param("latitude", "-29.378")
                                        .param("longitude", "-50.875")
                                        .param("placeType", "cafe"))
                        .andExpect(status().isOk())
                        .andReturn();
        String typedBody = typed.getResponse().getContentAsString();
        assertTrue(typedBody.contains("Near Cafe"));
        assertFalse(typedBody.contains("Hotel Nearby"));
        assertFalse(typedBody.contains("Untyped Nearby"));
        assertFalse(typedBody.contains("Fsq Nearby Chicken"));
    }

    private void insertTyped(
            String name, double lat, double lon, String category, String types, String city) {
        jdbcTemplate.update(
                "INSERT INTO registration.place "
                        + "(name, address, city, latitude, longitude, origin, visibility, category, google_types, destination_id) "
                        + "VALUES (?, 'Rua', ?, ?, ?, 'GOOGLE', 'PUBLISHED', ?, ?, "
                        + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela'))",
                name,
                city,
                lat,
                lon,
                category,
                types);
    }
}
