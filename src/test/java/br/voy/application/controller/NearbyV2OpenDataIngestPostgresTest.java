package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import br.voy.infrastructure.job.CadasturSyncJob;
import br.voy.infrastructure.job.OpenDataSyncJob;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class NearbyV2OpenDataIngestPostgresTest {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
        registry.add("voy.opendata.osm.uri", () -> "classpath:opendata/osm-regional.json");
        registry.add("voy.opendata.fsq-os.uri", () -> "classpath:opendata/fsq-os-regional.json");
        registry.add(
                "voy.opendata.cadastur.uri", () -> "classpath:opendata/cadastur-regional.json");
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private OpenDataSyncJob openDataSyncJob;
    @Autowired private CadasturSyncJob cadasturSyncJob;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName(
            "Regional extracts persist every in-polygon row, reject far rows, and stay idempotent")
    void ingestPersistsRegionalRowsAndRejectsFarRows() {
        int firstOsmFsq = openDataSyncJob.run("gramado-canela");
        int firstCadastur = cadasturSyncJob.run("gramado-canela");

        assertEquals(6, firstOsmFsq);
        assertEquals(3, firstCadastur);
        assertEquals(3, countOrigin("OSM"));
        assertEquals(3, countOrigin("FSQ_OS"));
        assertEquals(3, countOrigin("CADASTUR"));
        assertEquals(0, countName("Cafe OSM Longe"));
        assertEquals(0, countName("Padaria FSQ Longe"));
        assertEquals(0, countName("Pousada Cad Longe"));
        assertEquals(3, countLink("OSM"));
        assertEquals(3, countLink("FSQ_OS"));
        assertEquals(3, countLink("CADASTUR"));

        int secondOsmFsq = openDataSyncJob.run("gramado-canela");
        int secondCadastur = cadasturSyncJob.run("gramado-canela");

        assertEquals(0, secondOsmFsq);
        assertEquals(0, secondCadastur);
        assertEquals(3, countOrigin("OSM"));
        assertEquals(3, countOrigin("FSQ_OS"));
        assertEquals(3, countOrigin("CADASTUR"));
        assertEquals(3, countLink("OSM"));
        assertEquals(3, countLink("FSQ_OS"));
        assertEquals(3, countLink("CADASTUR"));
    }

    private int countOrigin(String origin) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration.place WHERE origin = ?", Integer.class, origin);
    }

    private int countLink(String source) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration.place_source_link WHERE source = ?",
                Integer.class,
                source);
    }

    private int countName(String name) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration.place WHERE name = ?", Integer.class, name);
    }
}
