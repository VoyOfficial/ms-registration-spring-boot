package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.GeoPolygon;
import br.voy.domain.entity.OpenPlaceRecord;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.service.CurationService;
import br.voy.domain.service.LocalPlaceSignals;
import br.voy.domain.service.LocalScoreCalculator;
import br.voy.domain.service.OpenDataIngestionService;
import br.voy.infrastructure.ingestion.CadasturAdapter;
import br.voy.infrastructure.ingestion.FsqOsPlacesAdapter;
import br.voy.infrastructure.ingestion.OsmExtractAdapter;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class IsChainIngestionPostgresTest {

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
    @Autowired private CurationService curationService;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private PlaceRepository placeRepository;
    @Autowired private LocalPlaceSignals localPlaceSignals;
    @Autowired private LocalScoreCalculator localScoreCalculator;

    @MockBean private CurrentUserPort currentUserPort;

    @Test
    @DisplayName("OSM brand and FSQ chains set is_chain; Cadastur stays false; hidden/value follow")
    void ingestionSetsChainFromOpenSources() {
        openDataIngestionService.ingest(
                new OsmExtractAdapter("classpath:opendata/osm-overpass.json", "").readAll(),
                GRAMADO,
                3);
        openDataIngestionService.ingest(
                new FsqOsPlacesAdapter("classpath:opendata/fsq-os-native.json", "").readAll(),
                GRAMADO,
                3);
        openDataIngestionService.ingest(
                new CadasturAdapter("classpath:opendata/cadastur-native.csv", "").readAll(),
                GRAMADO,
                3);

        assertEquals(Boolean.TRUE, chain("Lago Negro"));
        assertEquals(Boolean.FALSE, chain("Mirante Vale"));
        assertEquals(Boolean.TRUE, chain("Rede FSQ"));
        assertEquals(Boolean.FALSE, chain("Padaria Independente"));
        assertEquals(Boolean.FALSE, chain("Pousada CSV"));

        var chained =
                placeRepository.findResolvablePlaces().stream()
                        .filter(
                                place ->
                                        "Lago Negro".equals(place.getName())
                                                && place.getOrigin()
                                                        == br.voy.domain.entity.PlaceOrigin.OSM)
                        .findFirst()
                        .orElseThrow();
        var signals = localPlaceSignals.signals(chained, java.util.List.of());
        String json = localScoreCalculator.calculate(signals).getSignalsJson();
        assertTrue(json.contains("\"hidden\":0"));
        assertTrue(json.contains("\"value\":0"));
        assertTrue(chained.isChain());
        assertFalse(
                placeRepository.findResolvablePlaces().stream()
                        .filter(
                                place ->
                                        "Pousada CSV".equals(place.getName())
                                                && place.getOrigin()
                                                        == br.voy.domain.entity.PlaceOrigin
                                                                .CADASTUR)
                        .findFirst()
                        .orElseThrow()
                        .isChain());
    }

    @Test
    @DisplayName("Curator verdict never writes is_chain on the migrated schema")
    void curatorDoesNotWriteChain() {
        openDataIngestionService.ingest(
                new OsmExtractAdapter("classpath:opendata/osm-overpass.json", "").readAll(),
                GRAMADO,
                3);
        assertEquals(Boolean.TRUE, chain("Lago Negro"));

        Long userId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.\"user\" "
                                + "(name, surname, phone, date_birth, sex, marital_status, city, state, cpf, occupation) "
                                + "VALUES ('Lia', 'Costa', '54000000000077', TIMESTAMP '1991-02-02', "
                                + "'FEMALE', 'SINGLE', 'City', 'RS', '10987654377', 'Guide') RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.curator (user_id, active) VALUES (?, TRUE)", userId);
        jdbcTemplate.update(
                "INSERT INTO registration.user_role (user_id, role_id) "
                        + "SELECT ?, id FROM registration.role WHERE name = 'CURATOR'",
                userId);
        when(currentUserPort.getCurrentUserId()).thenReturn(userId);

        curationService.curate(
                Place.builder()
                        .name("Lago Negro")
                        .latitude(-29.378)
                        .longitude(-50.876)
                        .chain(false)
                        .build(),
                "LOCAL",
                "keep chain from ingest",
                null);
        assertEquals(Boolean.TRUE, chain("Lago Negro"));

        Place created =
                curationService.curate(
                        Place.builder()
                                .name("Curator Only Cafe")
                                .latitude(-29.381)
                                .longitude(-50.879)
                                .chain(true)
                                .build(),
                        "LOCAL",
                        "curator must not mark a chain",
                        null);
        assertEquals(
                Boolean.FALSE,
                jdbcTemplate.queryForObject(
                        "SELECT is_chain FROM registration.place WHERE id = ?",
                        Boolean.class,
                        created.getId()));
    }

    @Test
    @DisplayName("Reingest updates is_chain from the open source on the migrated schema")
    void reingestUpdatesChainFromSource() {
        openDataIngestionService.ingest(
                new OsmExtractAdapter("classpath:opendata/osm-overpass.json", "").readAll(),
                GRAMADO,
                3);
        assertEquals(Boolean.TRUE, chain("Lago Negro"));

        openDataIngestionService.ingest(
                List.of(
                        OpenPlaceRecord.builder()
                                .externalId("node/101")
                                .name("Lago Negro")
                                .latitude(-29.378)
                                .longitude(-50.876)
                                .category("attraction")
                                .source(PlaceSource.OSM)
                                .chain(false)
                                .build()),
                GRAMADO,
                3);
        assertEquals(Boolean.FALSE, chain("Lago Negro"));

        openDataIngestionService.ingest(
                List.of(
                        OpenPlaceRecord.builder()
                                .externalId("node/101")
                                .name("Lago Negro")
                                .latitude(-29.378)
                                .longitude(-50.876)
                                .category("attraction")
                                .source(PlaceSource.OSM)
                                .chain(true)
                                .build()),
                GRAMADO,
                3);
        assertEquals(Boolean.TRUE, chain("Lago Negro"));
    }

    @Test
    @DisplayName("OSM brand:wikidata sets is_chain on the migrated schema")
    void osmBrandWikidataSetsChain() throws Exception {
        java.nio.file.Path overpass =
                java.nio.file.Files.createTempFile("osm-wikidata-ingest-", ".json");
        java.nio.file.Files.writeString(
                overpass,
                "{\"elements\":[{\"type\":\"node\",\"id\":501,\"lat\":-29.382,\"lon\":-50.878,"
                        + "\"tags\":{\"name\":\"Wiki Chain Cafe\",\"tourism\":\"attraction\","
                        + "\"brand:wikidata\":\"Q38076\"}}]}");
        openDataIngestionService.ingest(
                new OsmExtractAdapter(overpass.toString(), "").readAll(), GRAMADO, 3);
        assertEquals(Boolean.TRUE, chain("Wiki Chain Cafe"));
        java.nio.file.Files.deleteIfExists(overpass);
    }

    private Boolean chain(String name) {
        return jdbcTemplate.queryForObject(
                "SELECT is_chain FROM registration.place WHERE name = ? AND origin IN ('OSM','FSQ_OS','CADASTUR')",
                Boolean.class,
                name);
    }
}
