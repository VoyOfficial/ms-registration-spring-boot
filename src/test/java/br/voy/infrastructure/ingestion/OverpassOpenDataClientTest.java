package br.voy.infrastructure.ingestion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.GeoPolygon;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OverpassOpenDataClientTest {

    @Test
    @DisplayName("Empty ring has no bbox and a large bbox is tiled")
    void emptyRingHasNoWorldBboxAndLargeBoxIsTiled() {
        // cenary
        GeoPolygon large =
                GeoPolygon.of(
                        List.of(
                                new double[] {-24.0, -47.0},
                                new double[] {-24.0, -46.4},
                                new double[] {-23.3, -46.4},
                                new double[] {-23.3, -47.0}));

        // action
        double[] box = OverpassOpenDataClient.bbox(large, 3d);
        List<double[]> tiles = OverpassOpenDataClient.tiles(box);

        // validation
        assertNull(OverpassOpenDataClient.bbox(GeoPolygon.of(List.of()), 3d));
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
    @DisplayName("Sao Paulo bbox with 3 km buffer needs 30 tiles and fits the default cap")
    void saoPauloBboxFitsDefaultTileCap() {
        // cenary
        GeoPolygon saoPaulo =
                GeoPolygon.of(
                        List.of(
                                new double[] {-24.0082209, -46.825514},
                                new double[] {-24.0082209, -46.3650844},
                                new double[] {-23.3566039, -46.3650844},
                                new double[] {-23.3566039, -46.825514},
                                new double[] {-24.0082209, -46.825514}));

        // action
        double[] box = OverpassOpenDataClient.bbox(saoPaulo, 3d);
        int tiles = OverpassOpenDataClient.tiles(box).size();

        // validation
        assertEquals(30, tiles);
        assertTrue(tiles > 16);
        assertTrue(tiles <= OverpassOpenDataClient.DEFAULT_MAX_TILES);
    }

    @Test
    @DisplayName("Huge bbox keeps downloaded tiles and stops at the configured cap")
    void hugeBboxStopsAtTileCap() throws Exception {
        // cenary
        OverpassStubServer stub =
                new OverpassStubServer(
                        "{\"elements\":[{\"type\":\"node\",\"id\":1,\"lat\":-27.5,\"lon\":-52.5,"
                                + "\"tags\":{\"name\":\"Tile Keep\",\"amenity\":\"cafe\"}}]}");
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

            // action
            byte[] payload = client.fetchPlaces(huge, 0d);

            // validation
            assertTrue(new String(payload, StandardCharsets.UTF_8).contains("Tile Keep"));
            assertEquals(4, stub.requests());
        } finally {
            stub.stop();
        }
    }
}
