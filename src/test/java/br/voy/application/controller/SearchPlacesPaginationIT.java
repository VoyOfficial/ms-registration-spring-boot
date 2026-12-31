package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.MsRegistrationSpringBootApplication;
import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.repository.PlaceRepository;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
        properties = {
            "voy.services.places.nearbyPageSize=2",
            "voy.places.search.snapshot-max=2",
            "voy.services.mock.enable=false"
        })
@AutoConfigureMockMvc
class SearchPlacesPaginationIT {

    private static final double LATITUDE = -29.366054;
    private static final double LONGITUDE = -50.877113;
    private static final String INVALID_TOKEN_MESSAGE =
            "The pagination token is invalid or expired. Start again without nextPageToken.";

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired PlaceRepository placeRepository;

    @MockBean GooglePlacesPort googlePlacesPort;

    @BeforeEach
    void clean() {
        jdbcTemplate.update("DELETE FROM registration.search_snapshot");
        jdbcTemplate.update("DELETE FROM registration.place_photos");
        jdbcTemplate.update("DELETE FROM registration.place_source_link");
        jdbcTemplate.update("DELETE FROM registration.place");
        when(googlePlacesPort.textSearchWithoutPhotos(any(), any(), any(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(), null));
        when(googlePlacesPort.textSearch(any(), any(), any(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(), null));
    }

    @Test
    void pageTwoDoesNotRestartCloserDistances() throws Exception {
        Place far = place("g-far", "Restaurante Far", -29.385, -50.877);
        Place mid = place("g-mid", "Restaurante Mid", -29.376, -50.877);
        Place near = place("g-near", "Restaurante Near", -29.3662, -50.8772);
        when(googlePlacesPort.textSearchWithoutPhotos(
                        eq("restaurante"), any(), anyInt(), isNull(), isNull()))
                .thenReturn(new NearbyPlaces(List.of(far, mid), "google-2"));
        when(googlePlacesPort.textSearchWithoutPhotos(
                        eq("restaurante"), any(), anyInt(), isNull(), eq("google-2")))
                .thenReturn(new NearbyPlaces(List.of(near), null));

        JsonNode first = search("restaurante", null);
        JsonNode second = search("restaurante", first.path("nextPageToken").asText());

        assertEquals(2, first.path("places").size());
        assertEquals(1, second.path("places").size());
        double page1Last = distance(first.path("places").get(1));
        double page2First = distance(second.path("places").get(0));
        assertTrue(page2First >= page1Last);
        Set<String> ids = new HashSet<>();
        first.path("places").forEach(node -> ids.add(node.path("googlePlaceId").asText()));
        second.path("places").forEach(node -> ids.add(node.path("googlePlaceId").asText()));
        assertEquals(3, ids.size());
        Integer snapshots =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.search_snapshot", Integer.class);
        assertNotNull(snapshots);
        assertTrue(snapshots >= 1);
    }

    @Test
    void continuationKeepsSnapshotOrderWhenFindByIdsReturnsPrimaryKeyOrder() throws Exception {
        saveLocal("Spot Far", "ord-far", -29.385, -50.877);
        saveLocal("Spot Mid", "ord-mid", -29.376, -50.877);
        saveLocal("Spot Near", "ord-near", -29.3663, -50.8774);
        saveLocal("Spot Nearer", "ord-nearer", -29.3661, -50.8772);

        JsonNode first = search("Spot", null);
        JsonNode second = search("Spot", first.path("nextPageToken").asText());

        assertEquals("Spot Nearer", first.path("places").get(0).path("name").asText());
        assertEquals("Spot Near", first.path("places").get(1).path("name").asText());
        assertEquals("Spot Mid", second.path("places").get(0).path("name").asText());
        assertEquals("Spot Far", second.path("places").get(1).path("name").asText());
    }

    @Test
    void fullLocalPageDoesNotCallGoogle() throws Exception {
        saveLocal("Full A", "full-a", -29.3661, -50.8772);
        saveLocal("Full B", "full-b", -29.3663, -50.8774);
        saveLocal("Full C", "full-c", -29.3665, -50.8776);

        JsonNode first = search("Full", null);

        assertEquals(2, first.path("places").size());
        verify(googlePlacesPort, never())
                .textSearchWithoutPhotos(anyString(), any(), anyInt(), any(), any());
    }

    @Test
    void continuationDoesNotCallGoogle() throws Exception {
        saveLocal("Cont A", "cont-a", -29.3661, -50.8772);
        saveLocal("Cont B", "cont-b", -29.3663, -50.8774);
        saveLocal("Cont C", "cont-c", -29.3665, -50.8776);
        JsonNode first = search("Cont", null);
        search("Cont", first.path("nextPageToken").asText());
        verify(googlePlacesPort, never())
                .textSearchWithoutPhotos(anyString(), any(), anyInt(), any(), any());
        verify(googlePlacesPort, never()).textSearch(anyString(), any(), anyInt(), any(), any());
    }

    @Test
    void invalidTokenReturns400WithoutGoogle() throws Exception {
        mockMvc.perform(
                        post("/v1/places/search")
                                .param("place", "Pizza")
                                .param("latitude", String.valueOf(LATITUDE))
                                .param("longitude", String.valueOf(LONGITUDE))
                                .param("nextPageToken", "invalido")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_TOKEN_MESSAGE));
        verify(googlePlacesPort, never())
                .textSearchWithoutPhotos(anyString(), any(), anyInt(), any(), any());
    }

    @Test
    void expiredOrMissingSnapshotReturns400() throws Exception {
        saveLocal("Snap A", "snap-a", -29.3661, -50.8772);
        saveLocal("Snap B", "snap-b", -29.3663, -50.8774);
        saveLocal("Snap C", "snap-c", -29.3665, -50.8776);
        JsonNode first = search("Snap", null);
        String token = first.path("nextPageToken").asText();
        jdbcTemplate.update(
                "UPDATE registration.search_snapshot SET expires_at = NOW() - INTERVAL '1 minute'");
        mockMvc.perform(continuation("Snap", token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_TOKEN_MESSAGE));

        JsonNode again = search("Snap", null);
        jdbcTemplate.update("DELETE FROM registration.search_snapshot");
        mockMvc.perform(continuation("Snap", again.path("nextPageToken").asText()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_TOKEN_MESSAGE));
        verify(googlePlacesPort, never())
                .textSearchWithoutPhotos(anyString(), any(), anyInt(), any(), any());
    }

    @Test
    void bindingMismatchReturns400() throws Exception {
        saveLocal("Bind A", "bind-a", -29.3661, -50.8772);
        saveLocal("Bind B", "bind-b", -29.3663, -50.8774);
        saveLocal("Bind C", "bind-c", -29.3665, -50.8776);
        JsonNode first = search("Bind", null);
        String token = first.path("nextPageToken").asText();
        mockMvc.perform(continuation("Other", token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_TOKEN_MESSAGE));
        mockMvc.perform(continuation("Bind", token, LATITUDE + 0.01, LONGITUDE, "{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_TOKEN_MESSAGE));
        mockMvc.perform(continuation("Bind", token, LATITUDE, LONGITUDE + 0.01, "{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_TOKEN_MESSAGE));
        mockMvc.perform(
                        continuation(
                                "Bind", token, LATITUDE, LONGITUDE, "{\"types\":[\"Cafeteiras\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_TOKEN_MESSAGE));
        mockMvc.perform(
                        continuation(
                                "Bind",
                                token,
                                LATITUDE,
                                LONGITUDE,
                                "{\"ordination\":\"Mais avaliados\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_TOKEN_MESSAGE));
    }

    @Test
    void orderSurvivesNewSpringContextOnSamePostgres() throws Exception {
        saveLocal("Live A", "live-a", -29.3661, -50.8772);
        saveLocal("Live B", "live-b", -29.3663, -50.8774);
        saveLocal("Live C", "live-c", -29.3665, -50.8776);
        JsonNode first = search("Live", null);
        String token = first.path("nextPageToken").asText();
        double page1Last = distance(first.path("places").get(1));

        try (ConfigurableApplicationContext restarted = startRestartedContext()) {
            int port =
                    restarted.getEnvironment().getProperty("local.server.port", Integer.class, 0);
            TestRestTemplate rest = new TestRestTemplate();
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            ResponseEntity<String> response =
                    rest.postForEntity(
                            "http://127.0.0.1:"
                                    + port
                                    + "/api/registration/v1/places/search?place=Live&latitude="
                                    + LATITUDE
                                    + "&longitude="
                                    + LONGITUDE
                                    + "&nextPageToken="
                                    + token,
                            new HttpEntity<>("{}", headers),
                            String.class);
            assertEquals(200, response.getStatusCodeValue());
            JsonNode second = objectMapper.readTree(response.getBody());
            assertEquals(1, second.path("places").size());
            assertTrue(distance(second.path("places").get(0)) >= page1Last);
        }
    }

    @Test
    void snapshotExpiresAndCapEvictsOldest() throws Exception {
        jdbcTemplate.update(
                "INSERT INTO registration.search_snapshot (id, place_ids, expires_at) VALUES ('expired', '1', NOW() - INTERVAL '1 minute')");
        saveLocal("Cap A", "cap-a", -29.3661, -50.8772);
        saveLocal("Cap B", "cap-b", -29.3663, -50.8774);
        saveLocal("Cap C", "cap-c", -29.3665, -50.8776);
        search("Cap", null);
        Integer expired =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.search_snapshot WHERE id = 'expired'",
                        Integer.class);
        assertEquals(0, expired);
        String oldestId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.search_snapshot ORDER BY expires_at ASC, id ASC LIMIT 1",
                        String.class);

        saveLocal("Cap2 A", "cap2-a", -29.3661, -50.8772);
        saveLocal("Cap2 B", "cap2-b", -29.3663, -50.8774);
        saveLocal("Cap2 C", "cap2-c", -29.3665, -50.8776);
        search("Cap2", null);
        saveLocal("Cap3 A", "cap3-a", -29.3661, -50.8772);
        saveLocal("Cap3 B", "cap3-b", -29.3663, -50.8774);
        saveLocal("Cap3 C", "cap3-c", -29.3665, -50.8776);
        search("Cap3", null);
        Integer count =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.search_snapshot", Integer.class);
        Integer oldestStillPresent =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.search_snapshot WHERE id = ?",
                        Integer.class,
                        oldestId);
        assertNotNull(count);
        assertTrue(count <= 2);
        assertFalse(count < 1);
        assertEquals(0, oldestStillPresent);
    }

    private JsonNode search(String place, String token) throws Exception {
        var request =
                post("/v1/places/search")
                        .param("place", place)
                        .param("latitude", String.valueOf(LATITUDE))
                        .param("longitude", String.valueOf(LONGITUDE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}");
        if (token != null) {
            request.param("nextPageToken", token);
        }
        MvcResult result = mockMvc.perform(request).andReturn();
        int status = result.getResponse().getStatus();
        if (status == 200) {
            return objectMapper.readTree(result.getResponse().getContentAsString());
        }
        if (status == 204) {
            return objectMapper.readTree("{\"places\":[],\"nextPageToken\":null}");
        }
        throw new AssertionError("unexpected status " + status);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder continuation(
            String place, String token) {
        return continuation(place, token, LATITUDE, LONGITUDE, "{}");
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder continuation(
            String place, String token, double latitude, double longitude, String body) {
        return post("/v1/places/search")
                .param("place", place)
                .param("latitude", String.valueOf(latitude))
                .param("longitude", String.valueOf(longitude))
                .param("nextPageToken", token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private void saveLocal(String name, String googlePlaceId, double latitude, double longitude) {
        placeRepository.savePlace(
                Place.builder()
                        .googlePlaceId(googlePlaceId)
                        .name(name)
                        .address(name)
                        .rating(4.0f)
                        .userRatingsTotal(10)
                        .latitude(latitude)
                        .longitude(longitude)
                        .googleTypes("restaurant")
                        .photos(new ArrayList<>())
                        .build());
    }

    private static Place place(
            String googlePlaceId, String name, double latitude, double longitude) {
        return Place.builder()
                .googlePlaceId(googlePlaceId)
                .name(name)
                .address(name)
                .rating(4.0f)
                .userRatingsTotal(10)
                .latitude(latitude)
                .longitude(longitude)
                .googleTypes("restaurant")
                .photos(new ArrayList<>())
                .build();
    }

    private static double distance(JsonNode place) {
        return Double.parseDouble(
                place.path("distanceFromUserLocation").asText().replace(" km", "").trim());
    }

    private static ConfigurableApplicationContext startRestartedContext() {
        SpringApplication application =
                new SpringApplication(MsRegistrationSpringBootApplication.class);
        application.setWebApplicationType(WebApplicationType.SERVLET);
        return application.run(
                "--server.port=0",
                "--management.server.port=0",
                "--spring.datasource.url=" + NearbyV2PostgresSupport.jdbcUrl(),
                "--spring.datasource.username=" + NearbyV2PostgresSupport.username(),
                "--spring.datasource.password=" + NearbyV2PostgresSupport.password(),
                "--spring.datasource.driver-class-name=org.postgresql.Driver",
                "--spring.flyway.url=" + NearbyV2PostgresSupport.jdbcUrl(),
                "--spring.flyway.user=" + NearbyV2PostgresSupport.username(),
                "--spring.flyway.password=" + NearbyV2PostgresSupport.password(),
                "--spring.flyway.enabled=true",
                "--spring.jpa.hibernate.ddl-auto=none",
                "--spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect",
                "--voy.services.mock.enable=true",
                "--voy.services.places.nearbyPageSize=2",
                "--voy.security.require-api-token=false",
                "--voy.jobs.enabled=false",
                "--spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.groovy.template.GroovyTemplateAutoConfiguration");
    }
}
