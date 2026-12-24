package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import br.voy.domain.service.CoverageReportService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class CoverageSealOneSourcePostgresTest {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private CoverageReportService coverageReportService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName(
            "One successfully ingested open source stamps coverage; empty destination does not")
    void oneOpenSourceIsEnough() {
        jdbcTemplate.update(
                "INSERT INTO registration.destination (slug, name, buffer_km, default_radius_km) "
                        + "VALUES ('one-source', 'One Source', 3, 10)");
        Long destinationId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.destination WHERE slug = 'one-source'",
                        Long.class);
        Long placeId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place "
                                + "(name, address, latitude, longitude, origin, is_local, visibility, destination_id) "
                                + "VALUES ('Only Osm', 'Rua', -29.3, -50.8, 'OSM', FALSE, 'PUBLISHED', ?) RETURNING id",
                        Long.class,
                        destinationId);
        jdbcTemplate.update(
                "INSERT INTO registration.place_source_link (place_id, source, external_id, linked_at) "
                        + "VALUES (?, 'OSM', 'node/only', NOW())",
                placeId);

        coverageReportService.measureAndStore("one-source");

        assertNotNull(
                jdbcTemplate.queryForObject(
                        "SELECT coverage_verified_at FROM registration.destination WHERE slug = 'one-source'",
                        java.time.LocalDateTime.class));

        jdbcTemplate.update(
                "INSERT INTO registration.destination (slug, name, buffer_km, default_radius_km) "
                        + "VALUES ('empty-one', 'Empty', 3, 10)");
        coverageReportService.measureAndStore("empty-one");
        assertNull(
                jdbcTemplate.queryForObject(
                        "SELECT coverage_verified_at FROM registration.destination WHERE slug = 'empty-one'",
                        java.time.LocalDateTime.class));
    }
}
