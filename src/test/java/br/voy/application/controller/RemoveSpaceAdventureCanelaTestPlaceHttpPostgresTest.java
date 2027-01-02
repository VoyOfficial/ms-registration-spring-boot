package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.ports.TripadvisorPort;
import br.voy.domain.utils.DiscoverPaginationToken;
import br.voy.domain.utils.NearbyPaginationToken;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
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

@SpringBootTest
@AutoConfigureMockMvc
class RemoveSpaceAdventureCanelaTestPlaceHttpPostgresTest {

    private static final String TEST_PLACE_ID = "ChIJSpaceAdvCanelaTest01";
    private static final double LATITUDE = -29.3746;
    private static final double LONGITUDE = -50.8764;
    private static long deletedInternalId;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("46");
        deletedInternalId = readTestPlaceId();
        NearbyV2PostgresSupport.migrateTo("47");
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;

    @MockBean private GooglePlacesPort googlePlacesPort;
    @MockBean private TripadvisorPort tripadvisorPort;

    @BeforeEach
    void stubGoogle() {
        when(googlePlacesPort.getNearbyPlaces(any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(), null));
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(), null));
    }

    @Test
    @DisplayName("Recommendations HTTP omits the deleted V21 test place")
    void recommendationsOmitTestPlace() throws Exception {
        MvcResult result =
                mockMvc.perform(
                                get("/v1/places/recommendations")
                                        .param("latitude", String.valueOf(LATITUDE))
                                        .param("longitude", String.valueOf(LONGITUDE))
                                        .param("pageSize", "50"))
                        .andExpect(status().isOk())
                        .andReturn();
        assertOmitsTestPlace(result.getResponse().getContentAsString());
    }

    @Test
    @DisplayName("Nearby HTTP omits the deleted V21 test place")
    void nearbyOmitTestPlace() throws Exception {
        MvcResult result =
                mockMvc.perform(
                                get("/v1/places")
                                        .param("latitude", String.valueOf(LATITUDE))
                                        .param("longitude", String.valueOf(LONGITUDE))
                                        .param("radius", "10000"))
                        .andExpect(status().isOk())
                        .andReturn();
        assertOmitsTestPlace(result.getResponse().getContentAsString());
    }

    @Test
    @DisplayName("Discover HTTP omits the deleted V21 test place")
    void discoverOmitTestPlace() throws Exception {
        MvcResult result =
                mockMvc.perform(
                                get("/v1/places/discover")
                                        .param("latitude", String.valueOf(LATITUDE))
                                        .param("longitude", String.valueOf(LONGITUDE))
                                        .param("radius", "10000"))
                        .andExpect(status().isOk())
                        .andReturn();
        assertOmitsTestPlace(result.getResponse().getContentAsString());
    }

    @Test
    @DisplayName("Discover snapshot skips the deleted internal place id")
    void discoverSnapshotSkipsDeletedInternalId() throws Exception {
        jdbcTemplate.update("DELETE FROM registration.discover_snapshot");
        Long keptId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.place WHERE google_place_id = 'ChIJsdUuyRc1GZURg7Hy1kfaAeU'",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.discover_snapshot (id, place_ids, last_resort_ids, expires_at) VALUES (?, ?, '', NOW() + INTERVAL '1 hour')",
                "snap-96",
                deletedInternalId + "," + keptId);
        long expires = System.currentTimeMillis() + 1_800_000L;
        String token =
                DiscoverPaginationToken.encode(
                        new DiscoverPaginationToken.State(
                                NearbyPaginationToken.bindingOf(LATITUDE, LONGITUDE, 10000, ""),
                                0,
                                "snap-96",
                                expires));
        MvcResult result =
                mockMvc.perform(
                                get("/v1/places/discover")
                                        .param("latitude", String.valueOf(LATITUDE))
                                        .param("longitude", String.valueOf(LONGITUDE))
                                        .param("radius", "10000")
                                        .param("nextPageToken", token))
                        .andExpect(status().isOk())
                        .andReturn();
        String body = result.getResponse().getContentAsString();
        assertOmitsTestPlace(body);
        org.junit.jupiter.api.Assertions.assertTrue(body.contains("Fonte do Amor Eterno"));
    }

    private static void assertOmitsTestPlace(String body) {
        assertFalse(body.contains(TEST_PLACE_ID));
        assertFalse(body.contains("Space Adventure Canela"));
    }

    private static long readTestPlaceId() {
        try (Connection connection =
                        DriverManager.getConnection(
                                NearbyV2PostgresSupport.jdbcUrl(),
                                NearbyV2PostgresSupport.username(),
                                NearbyV2PostgresSupport.password());
                var statement = connection.createStatement();
                ResultSet rows =
                        statement.executeQuery(
                                "SELECT id FROM registration.place WHERE google_place_id = '"
                                        + TEST_PLACE_ID
                                        + "'")) {
            rows.next();
            return rows.getLong(1);
        } catch (Exception ex) {
            throw new IllegalStateException("test place id", ex);
        }
    }
}
