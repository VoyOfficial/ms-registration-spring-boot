package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import br.voy.domain.service.CoverageReportService;
import br.voy.infrastructure.ingestion.OverpassStubServer;
import br.voy.infrastructure.job.CadasturSyncJob;
import br.voy.infrastructure.job.OpenDataSyncJob;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class OpenDataFileUriOffPostgresIT {

    private static OverpassStubServer stub;

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) throws Exception {
        NearbyV2PostgresSupport.register(registry);
        stub =
                new OverpassStubServer(
                        "{\"elements\":[{\"type\":\"node\",\"id\":83001,\"lat\":-29.3746,\"lon\":-50.8764,"
                                + "\"tags\":{\"name\":\"Cafe Cover OSM\",\"amenity\":\"cafe\"}}]}");
        registry.add("voy.opendata.osm.uri", () -> "");
        registry.add("voy.opendata.fsq-os.uri", () -> "");
        registry.add("voy.opendata.cadastur.uri", () -> "");
        registry.add("voy.opendata.live-enabled", () -> "true");
        registry.add("voy.opendata.overpass-url", stub::url);
        registry.add("voy.jobs.catch-up-enabled", () -> "false");
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @AfterAll
    static void stopStub() {
        if (stub != null) {
            stub.stop();
        }
    }

    @Autowired private OpenDataSyncJob openDataSyncJob;
    @Autowired private CadasturSyncJob cadasturSyncJob;
    @Autowired private CoverageReportService coverageReportService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("Empty FSQ and Cadastur URIs download nothing and OSM live stamps coverage")
    void emptyFileUrisStayQuietAndOsmStampsCoverage() {
        int osm = openDataSyncJob.runAll();
        int cadastur = cadasturSyncJob.runAll();
        assertEquals(0, cadastur);
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE origin = 'FSQ_OS'",
                        Integer.class));
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE origin = 'CADASTUR'",
                        Integer.class));
        coverageReportService.measureAndStore("gramado-canela");
        assertNotNull(
                jdbcTemplate.queryForObject(
                        "SELECT coverage_verified_at FROM registration.destination WHERE slug = 'gramado-canela'",
                        java.sql.Timestamp.class));
        assertEquals(
                150,
                jdbcTemplate.queryForObject(
                        "SELECT daily_google_calls FROM registration.destination_quota q "
                                + "JOIN registration.destination d ON d.id = q.destination_id WHERE d.slug = 'gramado-canela'",
                        Integer.class));
        org.junit.jupiter.api.Assertions.assertTrue(osm >= 1);
    }
}
