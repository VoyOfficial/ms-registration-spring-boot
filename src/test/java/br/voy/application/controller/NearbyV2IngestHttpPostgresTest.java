package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
@AutoConfigureMockMvc
class NearbyV2IngestHttpPostgresTest extends NearbyV2HttpPostgresFixture {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Test
    @DisplayName("Open-data jobs ingest OSM, FSQ OS and Cadastur onto the migrated schema")
    void ingestJobsPersistOpenData() {
        int osmFsq = openDataSyncJob.run("gramado-canela");
        int cadastur = cadasturSyncJob.run("gramado-canela");
        assertTrue(osmFsq >= 2);
        assertTrue(cadastur >= 1);
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE name = 'Pousada Serra'",
                        Integer.class));
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place_source_link WHERE source = 'CADASTUR' AND external_id = 'cad-1'",
                        Integer.class));
    }

    @Test
    @DisplayName("Empty coverage sample does not stamp coverage_verified_at")
    void emptyCoverageDoesNotOpenFallback() {
        jdbcTemplate.update(
                "INSERT INTO registration.destination (slug, name, buffer_km, default_radius_km) "
                        + "VALUES ('empty-sample', 'Empty', 3, 10)");
        coverageReportService.measureAndStore("empty-sample");
        assertEquals(
                null,
                jdbcTemplate.queryForObject(
                        "SELECT coverage_verified_at FROM registration.destination WHERE slug = 'empty-sample'",
                        java.time.LocalDateTime.class));
    }

    @Test
    @DisplayName("Google enrichment writes a GOOGLE source link and geocodes missing coordinates")
    void enrichmentAndGeocodeUseGoogleLink() {
        geocodeOwnBaseRowWithoutGoogleId();
        Long id =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, origin, google_place_id, visibility) "
                                + "VALUES ('Missing Coords', 'Rua', 0, 0, 'OSM', 'ChIJ-geocode', 'PUBLISHED') RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.place_source_link (place_id, source, external_id) VALUES (?, 'GOOGLE', 'ChIJ-geocode')",
                id);
        when(googlePlacesPort.getPlaceFromText(any(), any()))
                .thenReturn(
                        br.voy.domain.entity.PlaceDetails.builder()
                                .latitude(-29.378)
                                .longitude(-50.875)
                                .build());
        when(googlePlacesPort.getPlaceDetails("ChIJ-geocode"))
                .thenReturn(
                        br.voy.domain.entity.PlaceDetails.builder()
                                .rating(4.0f)
                                .address("Rua Nova")
                                .build());
        jdbcTemplate.update(
                "UPDATE registration.place SET destination_id = (SELECT id FROM registration.destination WHERE slug = 'gramado-canela'), "
                        + "google_expires_at = NOW() - INTERVAL '2 days' WHERE id = ?",
                id);
        googleRevalidationJob.run();
        Double lat =
                jdbcTemplate.queryForObject(
                        "SELECT latitude FROM registration.place WHERE id = ?", Double.class, id);
        assertTrue(lat != 0d);
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place_source_link WHERE place_id = ? AND source = 'GOOGLE'",
                        Integer.class,
                        id));
    }
}
