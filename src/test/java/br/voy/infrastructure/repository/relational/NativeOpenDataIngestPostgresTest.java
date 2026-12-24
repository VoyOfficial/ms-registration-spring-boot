package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.GeoPolygon;
import br.voy.domain.service.OpenDataIngestionService;
import br.voy.infrastructure.ingestion.FsqOsPlacesAdapter;
import br.voy.infrastructure.ingestion.NativeOpenDataFixtures;
import br.voy.infrastructure.ingestion.OsmExtractAdapter;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class NativeOpenDataIngestPostgresTest {

    private static final GeoPolygon GRAMADO =
            br.voy.testsupport.GeoJsonPolygons.parse(
                    "{\"type\":\"Polygon\",\"coordinates\":[[[-51.05,-29.55],[-50.70,-29.55],[-50.70,-29.20],[-51.05,-29.20],[-51.05,-29.55]]]}");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private OpenDataIngestionService openDataIngestionService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Autowired
    private br.voy.domain.repository.TripadvisorMappingRepository tripadvisorMappingRepository;

    @Test
    @DisplayName(
            "OSM PBF and FSQ OS Parquet ingest into the migrated schema with chain and Tripadvisor mapping")
    void nativePbfAndParquetPersistOnMigratedSchema() throws Exception {
        int osmCreated =
                openDataIngestionService.ingest(
                        new OsmExtractAdapter(NativeOpenDataFixtures.osmPbf().toString(), "")
                                .readAll(),
                        GRAMADO,
                        3);
        int fsqCreated =
                openDataIngestionService.ingest(
                        new FsqOsPlacesAdapter(NativeOpenDataFixtures.fsqParquet().toString(), "")
                                .readAll(),
                        GRAMADO,
                        3);

        assertEquals(2, osmCreated);
        assertEquals(2, fsqCreated);
        assertEquals(Boolean.TRUE, chain("Lago PBF"));
        assertEquals(Boolean.FALSE, chain("Mirante PBF"));
        assertEquals(Boolean.TRUE, chain("Rede Parquet"));
        assertEquals(Boolean.FALSE, chain("Padaria Parquet Livre"));
        assertEquals("OSM", origin("Lago PBF"));
        assertEquals("FSQ_OS", origin("Rede Parquet"));
        assertEquals("attraction", category("Lago PBF"));
        assertEquals("Bakery", category("Rede Parquet"));
        assertEquals(
                "d301",
                jdbcTemplate.queryForObject(
                        "SELECT m.tripadvisor_location_id FROM registration.place_tripadvisor_mapping m "
                                + "JOIN registration.place p ON p.id = m.place_id WHERE p.name = 'Lago PBF'",
                        String.class));
        assertEquals(
                "d401",
                jdbcTemplate.queryForObject(
                        "SELECT m.tripadvisor_location_id FROM registration.place_tripadvisor_mapping m "
                                + "JOIN registration.place p ON p.id = m.place_id WHERE p.name = 'Rede Parquet'",
                        String.class));
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place_source_link WHERE source = 'OSM' AND external_id = 'node/301'",
                        Integer.class));
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place_source_link WHERE source = 'FSQ_OS' AND external_id = 'fsq-parquet-1'",
                        Integer.class));

        int osmAgain =
                openDataIngestionService.ingest(
                        new OsmExtractAdapter(NativeOpenDataFixtures.osmPbf().toString(), "")
                                .readAll(),
                        GRAMADO,
                        3);
        int fsqAgain =
                openDataIngestionService.ingest(
                        new FsqOsPlacesAdapter(NativeOpenDataFixtures.fsqParquet().toString(), "")
                                .readAll(),
                        GRAMADO,
                        3);
        assertEquals(0, osmAgain);
        assertEquals(0, fsqAgain);
        assertEquals(2, countOrigin("OSM"));
        assertEquals(2, countOrigin("FSQ_OS"));
        assertTrue(chain("Lago PBF"));
        assertFalse(chain("Mirante PBF"));
    }

    @Test
    @DisplayName("Auto-merge moves the Tripadvisor mapping onto the survivor for fallback lookup")
    void autoMergeMovesTripadvisorMappingToSurvivor() {
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility, category) "
                        + "VALUES ('Merge Map Cafe', 'Rua', -29.378, -50.876, 'OSM', 'PUBLISHED', 'cafe')");
        Long older =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.place WHERE name = 'Merge Map Cafe'",
                        Long.class);
        openDataIngestionService.ingest(
                List.of(
                        br.voy.domain.entity.OpenPlaceRecord.builder()
                                .externalId("node/merge-map")
                                .name("Merge Map Cafe")
                                .address("Rua")
                                .latitude(-29.378)
                                .longitude(-50.876)
                                .category("cafe")
                                .source(br.voy.domain.entity.PlaceSource.OSM)
                                .tripadvisorLocationId("d-merge-map")
                                .build()),
                GRAMADO,
                3);
        Long survivor =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.place WHERE name = 'Merge Map Cafe' AND merged_into_id IS NULL",
                        Long.class);
        assertEquals(older, survivor);
        assertEquals(
                "d-merge-map",
                tripadvisorMappingRepository
                        .findByPlaceId(survivor)
                        .orElseThrow()
                        .getTripadvisorLocationId());
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE name = 'Merge Map Cafe' AND merged_into_id IS NOT NULL",
                        Integer.class));
    }

    private Boolean chain(String name) {
        return jdbcTemplate.queryForObject(
                "SELECT is_chain FROM registration.place WHERE name = ?", Boolean.class, name);
    }

    private String origin(String name) {
        return jdbcTemplate.queryForObject(
                "SELECT origin FROM registration.place WHERE name = ?", String.class, name);
    }

    private String category(String name) {
        return jdbcTemplate.queryForObject(
                "SELECT category FROM registration.place WHERE name = ?", String.class, name);
    }

    private int countOrigin(String origin) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration.place WHERE origin = ?", Integer.class, origin);
    }
}
