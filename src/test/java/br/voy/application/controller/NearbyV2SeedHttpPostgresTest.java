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
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.ports.TripadvisorPort;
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
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
        properties = {
            "voy.places.recommendations.seed.enabled=true",
            "voy.places.recommendations.seed.minimum-sponsored=20"
        })
@AutoConfigureMockMvc
class NearbyV2SeedHttpPostgresTest {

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
    void stubGoogle() {
        when(googlePlacesPort.getNearbyPlaces(any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(), null));
    }

    @Test
    @DisplayName("Enabled seed fills recommendations with Voy recommended locals after sponsors")
    void seedFillsAfterSponsoredWhenCoverageIsVerified() throws Exception {
        jdbcTemplate.update(
                "UPDATE registration.destination SET coverage_verified_at = NOW() WHERE slug = 'gramado-canela'");
        jdbcTemplate.update(
                "INSERT INTO registration.place "
                        + "(name, address, latitude, longitude, origin, is_local, em_observacao, visibility, local_score, destination_id, status) "
                        + "VALUES ('Seed Local', 'Rua', -29.378, -50.875, 'CURATOR', TRUE, FALSE, 'PUBLISHED', 0.910, "
                        + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela'), FALSE)");
        jdbcTemplate.update(
                "UPDATE registration.place SET is_local = TRUE, local_score = 0.920 "
                        + "WHERE google_place_id = 'ChIJsdUuyRc1GZURg7Hy1kfaAeU'");

        MvcResult result =
                mockMvc.perform(
                                get("/v1/places/recommendations")
                                        .param("latitude", "-29.378")
                                        .param("longitude", "-50.875")
                                        .param("pageSize", "20"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.places[0].recommendationType").value("SPONSORED"))
                        .andReturn();
        String body = result.getResponse().getContentAsString();
        assertTrue(body.contains("Seed Local"));
        assertTrue(body.contains("VOY_RECOMMENDED"));
        assertEquals(1, body.split("Fonte do Amor Eterno", -1).length - 1);
        assertTrue(body.indexOf("Fonte do Amor Eterno") < body.indexOf("Seed Local"));
    }

    @Test
    @DisplayName("Seed excludes a far-away high-score place outside the request radius")
    void seedExcludesFarHighScorePlace() throws Exception {
        jdbcTemplate.update(
                "UPDATE registration.destination SET coverage_verified_at = NOW() WHERE slug = 'gramado-canela'");
        jdbcTemplate.update(
                "INSERT INTO registration.place "
                        + "(name, address, latitude, longitude, origin, is_local, em_observacao, visibility, local_score, destination_id, status) "
                        + "VALUES ('Far Seed', 'Rua', -23.550, -46.633, 'CURATOR', TRUE, FALSE, 'PUBLISHED', 0.990, "
                        + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela'), FALSE)");
        MvcResult result =
                mockMvc.perform(
                                get("/v1/places/recommendations")
                                        .param("latitude", "-29.378")
                                        .param("longitude", "-50.875")
                                        .param("range", "10")
                                        .param("pageSize", "20"))
                        .andExpect(status().isOk())
                        .andReturn();
        assertTrue(!result.getResponse().getContentAsString().contains("Far Seed"));
    }
}
