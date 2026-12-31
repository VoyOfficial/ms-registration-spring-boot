package br.voy.infrastructure.ingestion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.GeoPolygon;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OverpassOpenDataClientTest {

    @Test
    @DisplayName("Empty ring has no bbox and a large bbox is tiled")
    void emptyRingHasNoWorldBboxAndLargeBoxIsTiled() {
        assertNull(OverpassOpenDataClient.bbox(GeoPolygon.of(List.of()), 3d));
        GeoPolygon large =
                GeoPolygon.of(
                        List.of(
                                new double[] {-24.0, -47.0},
                                new double[] {-24.0, -46.4},
                                new double[] {-23.3, -46.4},
                                new double[] {-23.3, -47.0}));
        double[] box = OverpassOpenDataClient.bbox(large, 3d);
        List<double[]> tiles = OverpassOpenDataClient.tiles(box);

        assertTrue(tiles.size() > 1);
        for (double[] tile : tiles) {
            assertTrue(tile[2] - tile[0] <= OverpassOpenDataClient.TILE_DEGREES + 1e-9);
            assertTrue(tile[3] - tile[1] <= OverpassOpenDataClient.TILE_DEGREES + 1e-9);
            assertFalse(tile[0] <= -90 && tile[2] >= 90);
        }
        assertEquals(4, box.length);
        assertTrue(OverpassOpenDataClient.tiles(box).size() > 16);
    }

    @Test
    @DisplayName("Huge bbox emits at most the configured tile cap")
    void hugeBboxStopsAtTileCap() throws Exception {
        OverpassStubServer stub = new OverpassStubServer("{\"elements\":[]}");
        try {
            OverpassOpenDataClient client =
                    new OverpassOpenDataClient(stub.url(), "voy-test", 5000, 33554432, 4, "");
            GeoPolygon huge =
                    GeoPolygon.of(
                            List.of(
                                    new double[] {-30.0, -55.0},
                                    new double[] {-30.0, -50.0},
                                    new double[] {-25.0, -50.0},
                                    new double[] {-25.0, -55.0}));
            org.junit.jupiter.api.Assertions.assertThrows(
                    IllegalStateException.class, () -> client.fetchPlaces(huge, 0d));
            assertTrue(stub.requests() <= 4);
            assertTrue(stub.requests() > 0);
        } finally {
            stub.stop();
        }
    }
}
