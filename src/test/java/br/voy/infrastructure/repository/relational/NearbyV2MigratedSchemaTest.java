package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.OpenPlaceRecord;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceDetails;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.TouristHotspotRepository;
import br.voy.domain.service.CurationService;
import br.voy.domain.service.GoogleRevalidationService;
import br.voy.domain.service.LocalScoreCalculator;
import br.voy.domain.service.OpenDataIngestionService;
import br.voy.infrastructure.job.GoogleRevalidationJob;
import br.voy.infrastructure.job.LocalScoreRecomputeJob;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(
        properties = {
            "spring.datasource.url=jdbc:postgresql://localhost:5432/voy_nearby_v2_it",
            "spring.datasource.username=postgres",
            "spring.datasource.password=password",
            "spring.datasource.driver-class-name=org.postgresql.Driver",
            "spring.jpa.hibernate.ddl-auto=none",
            "voy.places.curators.seed-enabled=false"
        })
class NearbyV2MigratedSchemaTest {

    private static final String DATABASE = "voy_nearby_v2_it";

    static {
        migrate();
    }

    @Autowired private OpenDataIngestionService openDataIngestionService;
    @Autowired private CurationService curationService;
    @Autowired private PlaceRepository placeRepository;
    @Autowired private TouristHotspotRepository touristHotspotRepository;
    @Autowired private LocalScoreCalculator localScoreCalculator;
    @Autowired private GoogleRevalidationService googleRevalidationService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @MockBean private GooglePlacesPort googlePlacesPort;
    @MockBean private CurrentUserPort currentUserPort;

    @Test
    @DisplayName("Open-data ingest persists address and destination on the migrated place table")
    void openDataInsertSatisfiesNotNull() {
        int created =
                openDataIngestionService.ingest(
                        List.of(
                                OpenPlaceRecord.builder()
                                        .externalId("schema-osm-1")
                                        .name("Schema Osm")
                                        .latitude(-29.48)
                                        .longitude(-50.95)
                                        .category("cafe")
                                        .source(PlaceSource.OSM)
                                        .build()),
                        null,
                        0d);

        assertEquals(1, created);
        jdbcTemplate.query(
                "SELECT place.address, place.destination_id, place.origin "
                        + "FROM registration.place place "
                        + "JOIN registration.place_source_link link ON link.place_id = place.id "
                        + "WHERE link.source = 'OSM' AND link.external_id = 'schema-osm-1'",
                rs -> {
                    assertTrue(rs.next());
                    assertNotNull(rs.getString("address"));
                    assertNotNull(rs.getObject("destination_id"));
                    assertEquals("OSM", rs.getString("origin"));
                    return null;
                });
    }

    @Test
    @DisplayName("Curator create persists address, destination and place_curation")
    void curatorCreateSatisfiesNotNull() {
        Long userId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.\"user\" "
                                + "(name, surname, phone, date_birth, sex, marital_status, city, state, cpf, occupation) "
                                + "VALUES ('Ana', 'Silva', '54000000000000', TIMESTAMP '1990-01-01', "
                                + "'MALE', 'SINGLE', 'City', 'RS', '12345678901', 'Guide') RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.curator (user_id, active) VALUES (?, TRUE)", userId);
        when(currentUserPort.getCurrentUserId()).thenReturn(userId);

        Place saved =
                curationService.curate(
                        Place.builder()
                                .name("Schema Curator")
                                .latitude(-29.30)
                                .longitude(-50.80)
                                .build(),
                        "LOCAL",
                        "pond",
                        null);

        assertTrue(saved.isLocal());
        assertNotNull(saved.getAddress());
        assertNotNull(saved.getDestinationId());
        Integer curations =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place_curation WHERE place_id = ?",
                        Integer.class,
                        saved.getId());
        assertEquals(1, curations);
    }

    @Test
    @DisplayName("The recompute job persists a nonzero hotspot signal from tourist_hotspot")
    void recomputePersistsHotspot() {
        jdbcTemplate.update(
                "INSERT INTO registration.tourist_hotspot "
                        + "(destination_id, name, latitude, longitude, radius_meters, weight) "
                        + "SELECT id, 'Lago', -29.500, -51.000, 200, 1 "
                        + "FROM registration.destination WHERE slug = 'gramado-canela'");
        Place place =
                placeRepository.savePlace(
                        Place.builder()
                                .name("Schema Score")
                                .address("Rua Score")
                                .latitude(-29.482)
                                .longitude(-51.000)
                                .origin(PlaceOrigin.OSM)
                                .local(false)
                                .visibility(PlaceVisibility.PUBLISHED)
                                .build());

        new LocalScoreRecomputeJob(localScoreCalculator, placeRepository, touristHotspotRepository)
                .run();

        String signals =
                jdbcTemplate.queryForObject(
                        "SELECT local_score_signals FROM registration.place WHERE id = ?",
                        String.class,
                        place.getId());
        Double score =
                jdbcTemplate.queryForObject(
                        "SELECT local_score FROM registration.place WHERE id = ?",
                        Double.class,
                        place.getId());
        assertNotNull(score);
        assertTrue(score > 0d);
        Matcher hotspot = Pattern.compile("\"hotspot\":([0-9.]+)").matcher(signals);
        assertTrue(hotspot.find());
        assertTrue(Double.parseDouble(hotspot.group(1)) > 0.05d);
        assertTrue(signals.contains("\"localShare\":0"));
    }

    @Test
    @DisplayName("Revalidation writes destination_id and refreshes an expired Google row")
    void revalidationRefreshesExpiredRow() {
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, google_place_id, "
                        + "origin, is_local, em_observacao, visibility, is_chain, permanently_closed, "
                        + "google_expires_at) VALUES ('Legacy Google', 'Rua Velha', -29.40, -50.90, "
                        + "'ChIJ-schema-expired', 'GOOGLE', FALSE, FALSE, 'PUBLISHED', FALSE, FALSE, "
                        + "NOW() - INTERVAL '2 days')");
        when(googlePlacesPort.getPlaceDetails("ChIJ-schema-expired"))
                .thenReturn(
                        PlaceDetails.builder()
                                .rating(4.2f)
                                .address("Rua Nova")
                                .userRatingsTotal(3)
                                .build());

        int refreshed = new GoogleRevalidationJob(googleRevalidationService, placeRepository).run();

        assertTrue(refreshed >= 1);
        jdbcTemplate.query(
                "SELECT destination_id, rating, google_expires_at > NOW() AS fresh "
                        + "FROM registration.place WHERE google_place_id = 'ChIJ-schema-expired'",
                rs -> {
                    assertTrue(rs.next());
                    assertNotNull(rs.getObject("destination_id"));
                    assertEquals(4.2f, rs.getFloat("rating"));
                    assertTrue(rs.getBoolean("fresh"));
                    return null;
                });
    }

    private static void migrate() {
        try (Connection connection =
                DriverManager.getConnection(
                        "jdbc:postgresql://localhost:5432/postgres", "postgres", "password")) {
            connection.setAutoCommit(true);
            try (Statement statement = connection.createStatement()) {
                statement.execute(
                        "SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname = '"
                                + DATABASE
                                + "' AND pid <> pg_backend_pid()");
                statement.execute("DROP DATABASE IF EXISTS " + DATABASE);
                statement.execute("CREATE DATABASE " + DATABASE);
            }
        } catch (Exception ex) {
            throw new IllegalStateException("nearby v2 schema database", ex);
        }
        Flyway.configure()
                .dataSource("jdbc:postgresql://localhost:5432/" + DATABASE, "postgres", "password")
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }
}
