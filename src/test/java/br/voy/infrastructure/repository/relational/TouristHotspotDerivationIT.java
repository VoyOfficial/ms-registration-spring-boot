package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.Destination;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.service.TouristHotspotDerivationService;
import br.voy.infrastructure.job.LocalScoreRecomputeJob;
import br.voy.infrastructure.job.TouristHotspotDerivationJob;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class TouristHotspotDerivationIT {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private TouristHotspotDerivationJob touristHotspotDerivationJob;
    @Autowired private LocalScoreRecomputeJob localScoreRecomputeJob;
    @Autowired private DestinationRepository destinationRepository;
    @Autowired private TouristHotspotDerivationService touristHotspotDerivationService;

    @SpyBean private br.voy.domain.repository.TouristHotspotRepository touristHotspotRepository;

    @Test
    @DisplayName(
            "Attraction cluster plus isolated viewpoint become two OSM zones; MANUAL rows stay; recompute marks observation")
    void derivesTwoZonesIdempotentlyAndMarksObservation() {
        Long destinationId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.destination WHERE slug = 'gramado-canela'",
                        Long.class);
        insertOsm("Parque A", "attraction", -29.3780, -50.8760, destinationId);
        insertOsm("Parque B", "attraction", -29.3782, -50.8761, destinationId);
        insertOsm("Mirante Isolado", "viewpoint", -29.3900, -50.8900, destinationId);
        jdbcTemplate.update(
                "INSERT INTO registration.tourist_hotspot "
                        + "(destination_id, name, latitude, longitude, radius_meters, weight, source) "
                        + "VALUES (?, 'Manual Keep', -29.370, -50.870, 400, 1, 'MANUAL')",
                destinationId);

        int first = touristHotspotDerivationJob.run();
        assertEquals(2, first);
        assertEquals(2, countSource(destinationId, "OSM_DERIVED"));
        assertEquals(1, countSource(destinationId, "MANUAL"));
        assertGeometry(destinationId);

        int second = touristHotspotDerivationJob.run();
        assertEquals(2, second);
        assertEquals(2, countSource(destinationId, "OSM_DERIVED"));
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.tourist_hotspot WHERE name = 'Manual Keep'",
                        Integer.class));

        long trapId = insertOsm("Cafe Trap", "cafe", -29.3781, -50.87605, destinationId);
        localScoreRecomputeJob.run();
        assertEquals(
                Boolean.TRUE,
                jdbcTemplate.queryForObject(
                        "SELECT em_observacao FROM registration.place WHERE id = ?",
                        Boolean.class,
                        trapId));

        Destination destination = destinationRepository.findBySlug("gramado-canela").orElseThrow();
        assertTrue(touristHotspotDerivationService.derive(destination) >= 2);
    }

    @Test
    @DisplayName("Museum and theme park OSM places become OSM_DERIVED zones")
    void museumAndThemeParkBecomeOsmDerivedZones() {
        Long destinationId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.destination WHERE slug = 'gramado-canela'",
                        Long.class);
        insertOsm("Museu Isolado", "museum", -29.4100, -50.9100, destinationId);
        insertOsm("Parque Tematico Isolado", "theme_park", -29.4300, -50.9300, destinationId);

        touristHotspotDerivationJob.run();

        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.tourist_hotspot "
                                + "WHERE destination_id = ? AND source = 'OSM_DERIVED' AND name = 'Museu Isolado'",
                        Integer.class,
                        destinationId));
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.tourist_hotspot "
                                + "WHERE destination_id = ? AND source = 'OSM_DERIVED' AND name = 'Parque Tematico Isolado'",
                        Integer.class,
                        destinationId));
    }

    @Test
    @DisplayName("A failure after deleting OSM_DERIVED rows keeps the previous zones")
    void failedReplaceKeepsPreviousOsmDerivedRows() {
        Long destinationId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.destination WHERE slug = 'gramado-canela'",
                        Long.class);
        insertOsm("Parque A", "attraction", -29.3780, -50.8760, destinationId);
        touristHotspotDerivationJob.run();
        int before = countSource(destinationId, "OSM_DERIVED");
        org.mockito.Mockito.doThrow(new IllegalStateException("save failed"))
                .when(touristHotspotRepository)
                .save(org.mockito.ArgumentMatchers.any());
        try {
            touristHotspotDerivationJob.run();
        } catch (RuntimeException ignored) {
            // job surfaces the save failure after the transactional rollback
        }
        assertEquals(before, countSource(destinationId, "OSM_DERIVED"));
        org.mockito.Mockito.reset(touristHotspotRepository);
    }

    private long insertOsm(
            String name, String category, double lat, double lon, Long destinationId) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO registration.place "
                        + "(name, address, latitude, longitude, origin, is_local, em_observacao,"
                        + " visibility, category, destination_id) "
                        + "VALUES (?, 'Rua', ?, ?, 'OSM', FALSE, FALSE, 'PUBLISHED', ?, ?) RETURNING id",
                Long.class,
                name,
                lat,
                lon,
                category,
                destinationId);
    }

    private void assertGeometry(Long destinationId) {
        var cluster =
                jdbcTemplate.queryForMap(
                        "SELECT name, latitude, longitude, radius_meters, weight FROM registration.tourist_hotspot "
                                + "WHERE destination_id = ? AND source = 'OSM_DERIVED' AND name = 'Parque B'",
                        destinationId);
        assertEquals("Parque B", cluster.get("name"));
        assertEquals(-29.3781, ((Number) cluster.get("latitude")).doubleValue(), 0.0002);
        assertEquals(-50.87605, ((Number) cluster.get("longitude")).doubleValue(), 0.0002);
        assertEquals(300, ((Number) cluster.get("radius_meters")).intValue());
        assertEquals(0.4d, ((Number) cluster.get("weight")).doubleValue(), 0.001);
        var isolated =
                jdbcTemplate.queryForMap(
                        "SELECT name, radius_meters, weight FROM registration.tourist_hotspot "
                                + "WHERE destination_id = ? AND source = 'OSM_DERIVED' AND name = 'Mirante Isolado'",
                        destinationId);
        assertEquals("Mirante Isolado", isolated.get("name"));
        assertEquals(300, ((Number) isolated.get("radius_meters")).intValue());
        assertEquals(0.2d, ((Number) isolated.get("weight")).doubleValue(), 0.001);
    }

    private int countSource(Long destinationId, String source) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration.tourist_hotspot WHERE destination_id = ? AND source = ?",
                Integer.class,
                destinationId,
                source);
    }
}
