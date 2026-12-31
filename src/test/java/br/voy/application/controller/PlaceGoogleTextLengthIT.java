package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceDetails;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.entity.SponsorshipEligibility;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.ports.SponsorshipEligibilityPort;
import br.voy.domain.service.PlacePersistService;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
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

@SpringBootTest
@AutoConfigureMockMvc
class PlaceGoogleTextLengthIT {

    private static final String QA_NAME =
            "Toda Hora Borges de Medeiros: Restaurante, Conveniência e Delivery";
    private static final double GRAMADO_LAT = -29.3746;
    private static final double GRAMADO_LNG = -50.8764;
    private static long relfilenodeAfterV46;
    private static long relfilenodeAfterV47;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("46");
        relfilenodeAfterV46 = placeRelfilenode();
        NearbyV2PostgresSupport.migrateTo("47");
        relfilenodeAfterV47 = placeRelfilenode();
    }

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired PlacePersistService placePersistService;

    @MockBean GooglePlacesPort googlePlacesPort;
    @MockBean SponsorshipEligibilityPort sponsorshipEligibilityPort;

    @BeforeEach
    void cleanPlaces() {
        jdbcTemplate.update("DELETE FROM registration.place_photos");
        jdbcTemplate.update("DELETE FROM registration.place_source_link");
        jdbcTemplate.update("DELETE FROM registration.user_saved_places");
        jdbcTemplate.update("DELETE FROM registration.place_curation");
        jdbcTemplate.update("DELETE FROM registration.place_dedup_candidate");
        jdbcTemplate.update("DELETE FROM registration.place_tripadvisor_mapping");
        jdbcTemplate.update("UPDATE registration.place SET merged_into_id = NULL");
        jdbcTemplate.update("DELETE FROM registration.place");
    }

    @Test
    void nameColumnAcceptsQaGoogleName() {
        assertEquals(255, characterMaximumLength("name"));
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                        + "VALUES (?, 'Rua', ?, ?, 'GOOGLE', 'PUBLISHED')",
                QA_NAME,
                GRAMADO_LAT,
                GRAMADO_LNG);
        assertEquals(
                QA_NAME,
                jdbcTemplate.queryForObject(
                        "SELECT name FROM registration.place WHERE name = ?",
                        String.class,
                        QA_NAME));
        assertEquals(66, QA_NAME.length());
    }

    @Test
    void searchPersistsFullGoogleName() throws Exception {
        when(googlePlacesPort.textSearch(eq("restaurante"), any(), any(), any(), any()))
                .thenReturn(
                        new NearbyPlaces(List.of(googlePlace(QA_NAME, "ChIJ-qa-search")), null));

        mockMvc.perform(
                        post("/v1/places/search")
                                .param("place", "restaurante")
                                .param("latitude", Double.toString(GRAMADO_LAT))
                                .param("longitude", Double.toString(GRAMADO_LNG))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.places[0].name").value(QA_NAME));

        assertEquals(
                QA_NAME,
                jdbcTemplate.queryForObject(
                        "SELECT name FROM registration.place WHERE google_place_id = 'ChIJ-qa-search'",
                        String.class));
    }

    @Test
    void nearbySaveIfAbsentPersistsFullGoogleName() {
        placePersistService.saveIfAbsent(googlePlace(QA_NAME, "ChIJ-qa-nearby"));
        assertEquals(
                QA_NAME,
                jdbcTemplate.queryForObject(
                        "SELECT name FROM registration.place WHERE google_place_id = 'ChIJ-qa-nearby'",
                        String.class));
    }

    @Test
    void addressLongerThan100Persists() {
        assertEquals(255, characterMaximumLength("address"));
        String address =
                "Avenida das Hortensias numero 12345 bairro Planalto Gramado Rio Grande do Sul Brasil 95670000 complemento fundos loja";
        assertTrue(address.length() > 100);
        assertTrue(address.length() <= 255);
        Place place =
                googlePlace("Cafe Address", "ChIJ-qa-address").toBuilder().address(address).build();
        placePersistService.saveIfAbsent(place);
        assertEquals(
                address,
                jdbcTemplate.queryForObject(
                        "SELECT address FROM registration.place WHERE google_place_id = 'ChIJ-qa-address'",
                        String.class));
    }

    @Test
    void registryPersistsLongCityAndContact() throws Exception {
        assertEquals(255, characterMaximumLength("city"));
        assertEquals(255, characterMaximumLength("contact"));
        String city = "Vila Bela da Santíssima Trindade";
        String contact = "+55 (54) 99999-1234 ramal 12";
        assertEquals(32, city.length());
        assertTrue(contact.length() > 20);
        when(sponsorshipEligibilityPort.resolveForRegistration("Cafe Long City", city))
                .thenReturn(
                        SponsorshipEligibility.builder()
                                .approved(true)
                                .subscriptionActive(true)
                                .build());
        when(googlePlacesPort.getPlaceFromText("Cafe Long City", city))
                .thenReturn(
                        PlaceDetails.builder()
                                .googlePlaceId("ChIJ-qa-registry")
                                .name("Cafe Long City")
                                .contact(contact)
                                .address("Rua A, " + city + " - MT, Brasil")
                                .latitude(GRAMADO_LAT)
                                .longitude(GRAMADO_LNG)
                                .build());

        mockMvc.perform(
                        post("/v1/places")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Cafe Long City\",\"city\":\""
                                                + city
                                                + "\",\"ranking\":2}"))
                .andExpect(status().isCreated());

        assertEquals(
                city,
                jdbcTemplate.queryForObject(
                        "SELECT city FROM registration.place WHERE google_place_id = 'ChIJ-qa-registry'",
                        String.class));
        assertEquals(
                contact,
                jdbcTemplate.queryForObject(
                        "SELECT contact FROM registration.place WHERE google_place_id = 'ChIJ-qa-registry'",
                        String.class));
    }

    @Test
    void googleTypesPersistAsText() {
        assertEquals("text", columnDataType("google_types"));
        String types = ("restaurant," + "food,").repeat(80) + "point_of_interest";
        assertTrue(types.length() > 500);
        Place place =
                googlePlace("Cafe Types", "ChIJ-qa-types").toBuilder().googleTypes(types).build();
        placePersistService.saveIfAbsent(place);
        assertEquals(
                types,
                jdbcTemplate.queryForObject(
                        "SELECT google_types FROM registration.place WHERE google_place_id = 'ChIJ-qa-types'",
                        String.class));
    }

    @Test
    void nameLongerThan255IsClipped() throws Exception {
        String longName = "N".repeat(256);
        placePersistService.saveIfAbsent(googlePlace(longName, "ChIJ-qa-clip"));
        assertEquals(
                longName.substring(0, 255),
                jdbcTemplate.queryForObject(
                        "SELECT name FROM registration.place WHERE google_place_id = 'ChIJ-qa-clip'",
                        String.class));
        String sql =
                Files.readString(
                                Path.of(
                                        "src/main/resources/db/migration/V47__widen_place_google_text.sql"))
                        .toLowerCase(Locale.ROOT);
        assertTrue(sql.contains("varchar(255)"));
        assertTrue(sql.contains("google_types type text"));
        assertTrue(!sql.contains("password"));
        assertTrue(!sql.contains("secret"));
    }

    @Test
    void widenedColumnsKeepIndexesAndHaveNoViews() {
        Integer views =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM information_schema.views WHERE table_schema = 'registration'",
                        Integer.class);
        assertEquals(0, views);
        assertIndex("place_pkey");
        assertIndex("place_document_key");
        assertIndex("uk_place_google_place_id");
        assertIndex("idx_place_visibility_lat_lon");
        assertEquals(relfilenodeAfterV46, relfilenodeAfterV47);
        Integer applied =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '47' AND success = TRUE",
                        Integer.class);
        assertEquals(1, applied);
    }

    private Integer characterMaximumLength(String column) {
        return jdbcTemplate.queryForObject(
                "SELECT character_maximum_length FROM information_schema.columns "
                        + "WHERE table_schema = 'registration' AND table_name = 'place' AND column_name = ?",
                Integer.class,
                column);
    }

    private String columnDataType(String column) {
        return jdbcTemplate.queryForObject(
                "SELECT data_type FROM information_schema.columns "
                        + "WHERE table_schema = 'registration' AND table_name = 'place' AND column_name = ?",
                String.class,
                column);
    }

    private void assertIndex(String name) {
        Integer count =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM pg_indexes WHERE schemaname = 'registration' AND indexname = ?",
                        Integer.class,
                        name);
        assertEquals(1, count);
    }

    private static Place googlePlace(String name, String googlePlaceId) {
        return Place.builder()
                .name(name)
                .googlePlaceId(googlePlaceId)
                .address("Rua Coberta, Gramado")
                .latitude(GRAMADO_LAT)
                .longitude(GRAMADO_LNG)
                .visibility(PlaceVisibility.PUBLISHED)
                .build();
    }

    private static long placeRelfilenode() {
        try (Connection connection =
                        DriverManager.getConnection(
                                NearbyV2PostgresSupport.jdbcUrl(),
                                NearbyV2PostgresSupport.username(),
                                NearbyV2PostgresSupport.password());
                var statement = connection.createStatement();
                ResultSet rows =
                        statement.executeQuery(
                                "SELECT c.relfilenode FROM pg_class c "
                                        + "JOIN pg_namespace n ON n.oid = c.relnamespace "
                                        + "WHERE n.nspname = 'registration' AND c.relname = 'place'")) {
            rows.next();
            return rows.getLong(1);
        } catch (Exception ex) {
            throw new IllegalStateException("place relfilenode", ex);
        }
    }
}
