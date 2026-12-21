package br.voy.infrastructure.ingestion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.OpenPlaceRecord;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class NativeOpenDataAdapterTest {

    @Test
    @DisplayName("OSM Overpass JSON becomes the simplified contract with brand and tripadvisor")
    void osmOverpassMapsNativeFields() {
        List<OpenPlaceRecord> records =
                new OsmExtractAdapter("classpath:opendata/osm-overpass.json").readAll();

        assertEquals(2, records.size());
        OpenPlaceRecord attraction = records.get(0);
        assertEquals("node/101", attraction.getExternalId());
        assertEquals("Lago Negro", attraction.getName());
        assertEquals("attraction", attraction.getCategory());
        assertTrue(attraction.isChain());
        assertEquals("d111", attraction.getTripadvisorLocationId());
        assertEquals("viewpoint", records.get(1).getCategory());
        assertFalse(records.get(1).isChain());
    }

    @Test
    @DisplayName("OSM GeoJSON becomes the simplified contract")
    void osmGeoJsonMapsNativeFields() {
        List<OpenPlaceRecord> records =
                new OsmExtractAdapter("classpath:opendata/osm-native.geojson").readAll();

        assertEquals(1, records.size());
        assertEquals("node/201", records.get(0).getExternalId());
        assertEquals("museum", records.get(0).getCategory());
        assertTrue(records.get(0).isChain());
        assertEquals("d201", records.get(0).getTripadvisorLocationId());
    }

    @Test
    @DisplayName("FSQ OS native JSON marks chain when chains is non-empty")
    void fsqNativeMapsChains() {
        List<OpenPlaceRecord> records =
                new FsqOsPlacesAdapter("classpath:opendata/fsq-os-native.json").readAll();

        assertEquals(2, records.size());
        assertEquals("fsq-native-1", records.get(0).getExternalId());
        assertTrue(records.get(0).isChain());
        assertFalse(records.get(1).isChain());
    }

    @Test
    @DisplayName("Cadastur CSV becomes the simplified contract and never marks a chain")
    void cadasturCsvNeverMarksChain() {
        List<OpenPlaceRecord> records =
                new CadasturAdapter("classpath:opendata/cadastur-native.csv").readAll();

        assertEquals(1, records.size());
        assertEquals("cad-native-1", records.get(0).getExternalId());
        assertEquals("Pousada CSV", records.get(0).getName());
        assertFalse(records.get(0).isChain());
    }

    @Test
    @DisplayName("OSM PBF becomes the simplified contract with brand and tripadvisor")
    void osmPbfMapsNativeFields() throws Exception {
        List<OpenPlaceRecord> records =
                new OsmExtractAdapter(NativeOpenDataFixtures.osmPbf().toString()).readAll();

        assertEquals(2, records.size());
        OpenPlaceRecord attraction = records.get(0);
        assertEquals("node/301", attraction.getExternalId());
        assertEquals("Lago PBF", attraction.getName());
        assertEquals("attraction", attraction.getCategory());
        assertTrue(attraction.isChain());
        assertEquals("d301", attraction.getTripadvisorLocationId());
        assertEquals("viewpoint", records.get(1).getCategory());
        assertFalse(records.get(1).isChain());
    }

    @Test
    @DisplayName("FSQ OS Parquet marks chain when chains is non-empty")
    void fsqParquetMapsChains() throws Exception {
        List<OpenPlaceRecord> records =
                new FsqOsPlacesAdapter(NativeOpenDataFixtures.fsqParquet().toString()).readAll();

        assertEquals(2, records.size());
        assertEquals("fsq-parquet-1", records.get(0).getExternalId());
        assertEquals("Bakery", records.get(0).getCategory());
        assertTrue(records.get(0).isChain());
        assertEquals("d401", records.get(0).getTripadvisorLocationId());
        assertFalse(records.get(1).isChain());
    }

    @Test
    @DisplayName("Simplified JSON extracts still load")
    void simplifiedJsonStillLoads() {
        assertEquals(
                4, new OsmExtractAdapter("classpath:opendata/osm-regional.json").readAll().size());
        assertEquals(
                4,
                new FsqOsPlacesAdapter("classpath:opendata/fsq-os-regional.json").readAll().size());
        assertEquals(
                4,
                new CadasturAdapter("classpath:opendata/cadastur-regional.json").readAll().size());
    }
}
