package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.GeoPolygon;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.service.LocalPlaceSignals;
import br.voy.domain.service.LocalScoreCalculator;
import br.voy.domain.service.OpenDataIngestionService;
import br.voy.infrastructure.ingestion.CadasturAdapter;
import br.voy.infrastructure.ingestion.FsqOsPlacesAdapter;
import br.voy.infrastructure.ingestion.OsmExtractAdapter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class IsChainIngestionPostgresTest {

    private static final GeoPolygon GRAMADO =
            GeoPolygon.parse(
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
    @Autowired private PlaceRepository placeRepository;
    @Autowired private LocalPlaceSignals localPlaceSignals;
    @Autowired private LocalScoreCalculator localScoreCalculator;

    @Test
    @DisplayName("OSM brand and FSQ chains set is_chain; Cadastur stays false; hidden/value follow")
    void ingestionSetsChainFromOpenSources() {
        openDataIngestionService.ingest(
                new OsmExtractAdapter("classpath:opendata/osm-overpass.json").readAll(),
                GRAMADO,
                3);
        openDataIngestionService.ingest(
                new FsqOsPlacesAdapter("classpath:opendata/fsq-os-native.json").readAll(),
                GRAMADO,
                3);
        openDataIngestionService.ingest(
                new CadasturAdapter("classpath:opendata/cadastur-native.csv").readAll(),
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

    private Boolean chain(String name) {
        return jdbcTemplate.queryForObject(
                "SELECT is_chain FROM registration.place WHERE name = ? AND origin IN ('OSM','FSQ_OS','CADASTUR')",
                Boolean.class,
                name);
    }
}
