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
                new OsmExtractAdapter("classpath:opendata/osm-overpass.json", "").readAll();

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
    void osmGeoJsonMapsNativeFields() throws Exception {
        List<OpenPlaceRecord> records =
                new OsmExtractAdapter("classpath:opendata/osm-native.geojson", "").readAll();

        assertEquals(1, records.size());
        assertEquals("node/201", records.get(0).getExternalId());
        assertEquals("museum", records.get(0).getCategory());
        assertTrue(records.get(0).isChain());
        assertEquals("d201", records.get(0).getTripadvisorLocationId());
        java.nio.file.Path polygon = java.nio.file.Files.createTempFile("osm-poly-", ".geojson");
        java.nio.file.Files.writeString(
                polygon,
                "{\"type\":\"FeatureCollection\",\"features\":[{\"type\":\"Feature\",\"id\":\"way/9\","
                        + "\"geometry\":{\"type\":\"Polygon\",\"coordinates\":[[[-50.88,-29.38],[-50.87,-29.38],[-50.87,-29.37],[-50.88,-29.37],[-50.88,-29.38]]]},"
                        + "\"properties\":{\"name\":\"Poly Park\",\"tourism\":\"attraction\"}}]}");
        List<OpenPlaceRecord> polygons = new OsmExtractAdapter(polygon.toString(), "").readAll();
        assertEquals(1, polygons.size());
        assertEquals(-29.376, polygons.get(0).getLatitude(), 0.002);
        assertEquals(-50.876, polygons.get(0).getLongitude(), 0.002);
        java.nio.file.Files.deleteIfExists(polygon);
    }

    @Test
    @DisplayName("FSQ OS native JSON marks chain when chains is non-empty")
    void fsqNativeMapsChains() {
        List<OpenPlaceRecord> records =
                new FsqOsPlacesAdapter("classpath:opendata/fsq-os-native.json", "").readAll();

        assertEquals(2, records.size());
        assertEquals("fsq-native-1", records.get(0).getExternalId());
        assertTrue(records.get(0).isChain());
        assertFalse(records.get(1).isChain());
    }

    @Test
    @DisplayName("Cadastur CSV becomes the simplified contract and never marks a chain")
    void cadasturCsvNeverMarksChain() {
        List<OpenPlaceRecord> records =
                new CadasturAdapter("classpath:opendata/cadastur-native.csv", "").readAll();

        assertEquals(1, records.size());
        assertEquals("cad-native-1", records.get(0).getExternalId());
        assertEquals("Pousada CSV", records.get(0).getName());
        assertFalse(records.get(0).isChain());
        String[] quoted =
                CadasturAdapter.splitCsv(
                        "cad-2,\"Pousada, Centro\",-29.3,-50.8,lodging,\"Rua A, 10\"");
        assertEquals("Pousada, Centro", quoted[1]);
        assertEquals("Rua A, 10", quoted[5]);
    }

    @Test
    @DisplayName("OSM PBF becomes the simplified contract with brand and tripadvisor")
    void osmPbfMapsNativeFields() throws Exception {
        List<OpenPlaceRecord> records =
                new OsmExtractAdapter(NativeOpenDataFixtures.osmPbf().toString(), "").readAll();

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
                new FsqOsPlacesAdapter(NativeOpenDataFixtures.fsqParquet().toString(), "")
                        .readAll();

        assertEquals(2, records.size());
        assertEquals("fsq-parquet-1", records.get(0).getExternalId());
        assertEquals("Bakery", records.get(0).getCategory());
        assertTrue(records.get(0).isChain());
        assertEquals("d401", records.get(0).getTripadvisorLocationId());
        assertFalse(records.get(1).isChain());
    }

    @Test
    @DisplayName("OSM Overpass and PBF skip unusable 0,0 coordinates")
    void osmSkipsUnusableCoordinates() throws Exception {
        java.nio.file.Path overpass = java.nio.file.Files.createTempFile("osm-zero-", ".json");
        java.nio.file.Files.writeString(
                overpass,
                "{\"elements\":[{\"type\":\"node\",\"id\":1,\"lat\":0,\"lon\":0,\"tags\":{\"name\":\"Zero\"}},"
                        + "{\"type\":\"node\",\"id\":2,\"lat\":-29.37,\"lon\":-50.87,\"tags\":{\"name\":\"Kept\"}}]}");
        List<OpenPlaceRecord> overpassRecords =
                new OsmExtractAdapter(overpass.toString(), "").readAll();
        assertEquals(1, overpassRecords.size());
        assertEquals("Kept", overpassRecords.get(0).getName());
        java.nio.file.Files.deleteIfExists(overpass);

        java.nio.file.Path pbf = NativeOpenDataFixtures.osmPbfWithZeroNode();
        List<OpenPlaceRecord> pbfRecords = new OsmExtractAdapter(pbf.toString(), "").readAll();
        assertEquals(2, pbfRecords.size());
        assertTrue(
                pbfRecords.stream()
                        .noneMatch(
                                record ->
                                        record.getLatitude() == 0d && record.getLongitude() == 0d));
    }

    @Test
    @DisplayName("FSQ OS Parquet skips a record whose coordinate is not a number")
    void fsqParquetSkipsBadCoordinate() throws Exception {
        List<OpenPlaceRecord> records =
                new FsqOsPlacesAdapter(
                                NativeOpenDataFixtures.fsqParquetBadCoordinate().toString(), "")
                        .readAll();
        assertEquals(1, records.size());
        assertEquals("fsq-parquet-ok", records.get(0).getExternalId());
    }

    @Test
    @DisplayName("OSM brand:wikidata marks the place as a chain")
    void osmBrandWikidataMarksChain() throws Exception {
        java.nio.file.Path overpass = java.nio.file.Files.createTempFile("osm-wikidata-", ".json");
        java.nio.file.Files.writeString(
                overpass,
                "{\"elements\":[{\"type\":\"node\",\"id\":501,\"lat\":-29.37,\"lon\":-50.87,"
                        + "\"tags\":{\"name\":\"Wiki Chain\",\"tourism\":\"attraction\","
                        + "\"brand:wikidata\":\"Q38076\"}}]}");
        List<OpenPlaceRecord> records = new OsmExtractAdapter(overpass.toString(), "").readAll();
        assertEquals(1, records.size());
        assertTrue(records.get(0).isChain());
        java.nio.file.Files.deleteIfExists(overpass);
    }

    @Test
    @DisplayName("Simplified JSON extracts still load")
    void simplifiedJsonStillLoads() {
        assertEquals(
                4,
                new OsmExtractAdapter("classpath:opendata/osm-regional.json", "").readAll().size());
        assertEquals(
                4,
                new FsqOsPlacesAdapter("classpath:opendata/fsq-os-regional.json", "")
                        .readAll()
                        .size());
        assertEquals(
                4,
                new CadasturAdapter("classpath:opendata/cadastur-regional.json", "")
                        .readAll()
                        .size());
    }
}
