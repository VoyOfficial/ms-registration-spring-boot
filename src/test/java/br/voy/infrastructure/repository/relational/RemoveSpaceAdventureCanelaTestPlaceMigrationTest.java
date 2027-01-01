package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RemoveSpaceAdventureCanelaTestPlaceMigrationTest {

    private static final String TEST_PLACE_ID = "ChIJSpaceAdvCanelaTest01";
    private static final List<String> KEPT_V21_IDS =
            List.of(
                    "ChIJsdUuyRc1GZURg7Hy1kfaAeU",
                    "ChIJkT12uPczGZURcExGzF48AoI",
                    "ChIJoW5_xxs2GZURGyI9uVrtAeY",
                    "ChIJWzOwRXM1GZURgCqEqfAbAiE",
                    "ChIJpQLdRlMzGZURHGysIJMbi3I",
                    "ChIJIYpuLR8xGZURIDT2A5S6Vog",
                    "ChIJ-ZdZYBc1GZURaaRRs7WmIAg",
                    "ChIJc9xQaBk1GZURAzZGz7paAeQ",
                    "ChIJYZJhix41GZURPZQ1hcAfIIo",
                    "ChIJCXYmbCY1GZURMMaJctqNAgQ");

    @Test
    @DisplayName("V47 deletes the V21 test place and its foreign-key children")
    void v47RemovesTestPlaceAndDependents() throws Exception {
        // cenary
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("46");
        try (Connection connection = open()) {
            long testPlaceId = placeId(connection, TEST_PLACE_ID);
            assertEquals(
                    1,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_source_link WHERE place_id = "
                                    + testPlaceId
                                    + " AND source = 'GOOGLE' AND external_id = '"
                                    + TEST_PLACE_ID
                                    + "'"));
            insertDependents(connection, testPlaceId);

            // action
            NearbyV2PostgresSupport.migrateTo("47");

            // validation
            assertEquals(0, countPlace(connection, TEST_PLACE_ID));
            for (String keptId : KEPT_V21_IDS) {
                assertEquals(1, countPlace(connection, keptId));
            }
            assertEquals(
                    0,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_source_link WHERE external_id = '"
                                    + TEST_PLACE_ID
                                    + "'"));
            assertEquals(1, countById(connection, testPlaceId));
            assertEquals("PUBLISHED", text(connection, testPlaceId, "visibility"));
            assertEquals(
                    1,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place WHERE merged_into_id = "
                                    + testPlaceId));
            assertEquals(
                    String.valueOf(testPlaceId),
                    mergedInto(connection, "ChIJ-merged-into-test-place"));
            long childId = placeId(connection, "ChIJ-merged-into-test-place");
            assertEquals(
                    0,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_tripadvisor_mapping WHERE place_id = "
                                    + childId
                                    + " AND tripadvisor_location_id = 'ta-96'"));
            assertEquals(
                    1,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_tripadvisor_mapping WHERE place_id = "
                                    + testPlaceId
                                    + " AND tripadvisor_location_id = 'ta-96'"));

            MigrationSupport.apply(connection, "V47__remove_space_adventure_canela_test_place.sql");
            assertEquals(0, countPlace(connection, TEST_PLACE_ID));
            assertEquals(1, countById(connection, testPlaceId));
            assertEquals(
                    String.valueOf(testPlaceId),
                    mergedInto(connection, "ChIJ-merged-into-test-place"));
            for (String keptId : KEPT_V21_IDS) {
                assertEquals(1, countPlace(connection, keptId));
            }
        }
    }

    @Test
    @DisplayName("V47 keeps a real survivor that inherited the test Google id")
    void v47KeepsSurvivorThatInheritedTestGoogleId() throws Exception {
        // cenary
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("46");
        try (Connection connection = open()) {
            long seedId = placeId(connection, TEST_PLACE_ID);
            long survivorId =
                    insertReturning(
                            connection,
                            "INSERT INTO registration.place (name, address, city, created_date, latitude, longitude, origin, visibility) "
                                    + "VALUES ('Real Canela Park', 'Rua Real 10', 'Canela', DATE '2024-01-01', -29.36010, -50.83600, 'OSM', 'PUBLISHED') RETURNING id");
            insertPhoto(connection, survivorId, "survivor-photo-96");
            MigrationSupport.execute(
                    connection,
                    "INSERT INTO registration.place_source_link (place_id, source, external_id) VALUES ("
                            + survivorId
                            + ", 'OSM', 'osm-real-canela-96')");
            moveTestIdOntoSurvivor(connection, seedId, survivorId);

            // action
            NearbyV2PostgresSupport.migrateTo("47");

            // validation
            assertEquals(1, countById(connection, seedId));
            assertEquals("PUBLISHED", text(connection, seedId, "visibility"));
            assertEquals(String.valueOf(survivorId), mergedIntoById(connection, seedId));
            assertEquals(1, countById(connection, survivorId));
            assertEquals("Real Canela Park", text(connection, survivorId, "name"));
            assertEquals("Rua Real 10", text(connection, survivorId, "address"));
            assertEquals("PUBLISHED", text(connection, survivorId, "visibility"));
            assertNull(googlePlaceId(connection, survivorId));
            assertEquals(0, countPlace(connection, TEST_PLACE_ID));
            assertEquals(
                    0,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_source_link WHERE source = 'GOOGLE' AND external_id = '"
                                    + TEST_PLACE_ID
                                    + "'"));
            assertEquals(
                    1,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_source_link WHERE place_id = "
                                    + survivorId
                                    + " AND source = 'OSM' AND external_id = 'osm-real-canela-96'"));
            assertEquals(
                    1,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_photos WHERE place_id = "
                                    + survivorId
                                    + " AND photo_reference = 'survivor-photo-96'"));
            for (String keptId : KEPT_V21_IDS) {
                assertEquals(1, countPlace(connection, keptId));
            }

            MigrationSupport.apply(connection, "V47__remove_space_adventure_canela_test_place.sql");
            assertEquals(1, countById(connection, survivorId));
            assertNull(googlePlaceId(connection, survivorId));
            assertEquals(1, countById(connection, seedId));
            assertEquals("PUBLISHED", text(connection, seedId, "visibility"));
        }
    }

    @Test
    @DisplayName("V47 hides a seed survivor without moving the child links")
    void v47HidesSeedSurvivorWithoutMovingChildLinks() throws Exception {
        // cenary
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("46");
        try (Connection connection = open()) {
            long seedId = placeId(connection, TEST_PLACE_ID);
            long childId =
                    insertReturning(
                            connection,
                            "INSERT INTO registration.place (google_place_id, name, address, city, created_date, latitude, longitude, origin, visibility, merged_into_id) "
                                    + "VALUES ('ChIJ-real-absorbed-96', 'Absorbed Real Place', 'Rua Abs 1', 'Canela', DATE '2026-01-02', -29.35970, -50.83550, 'OSM', 'PUBLISHED', "
                                    + seedId
                                    + ") RETURNING id");
            MigrationSupport.execute(
                    connection,
                    "INSERT INTO registration.place_source_link (place_id, source, external_id) VALUES ("
                            + seedId
                            + ", 'OSM', 'osm-absorbed')");
            MigrationSupport.execute(
                    connection,
                    "INSERT INTO registration.place_tripadvisor_mapping (place_id, tripadvisor_location_id, origin) VALUES ("
                            + seedId
                            + ", 'ta-real-96', 'OSM')");

            // action
            NearbyV2PostgresSupport.migrateTo("47");

            // validation
            assertEquals(1, countById(connection, seedId));
            assertEquals("PUBLISHED", text(connection, seedId, "visibility"));
            assertEquals(1, countById(connection, childId));
            assertEquals(String.valueOf(seedId), mergedIntoById(connection, childId));
            assertEquals(
                    1,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_source_link WHERE place_id = "
                                    + seedId
                                    + " AND source = 'OSM' AND external_id = 'osm-absorbed'"));
            assertEquals(
                    0,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_source_link WHERE place_id = "
                                    + childId
                                    + " AND source = 'OSM' AND external_id = 'osm-absorbed'"));
            assertEquals(
                    1,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_tripadvisor_mapping WHERE place_id = "
                                    + seedId
                                    + " AND tripadvisor_location_id = 'ta-real-96'"));
            assertEquals(
                    0,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_tripadvisor_mapping WHERE place_id = "
                                    + childId
                                    + " AND tripadvisor_location_id = 'ta-real-96'"));
            assertEquals(
                    0,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_source_link WHERE source = 'GOOGLE' AND external_id = '"
                                    + TEST_PLACE_ID
                                    + "'"));
        }
    }

    @Test
    @DisplayName("V47 hides the seed when a Google child has no Google id")
    void v47HidesSeedWithGoogleChildMissingGoogleId() throws Exception {
        // cenary
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("46");
        try (Connection connection = open()) {
            long seedId = placeId(connection, TEST_PLACE_ID);
            long childId =
                    insertReturning(
                            connection,
                            "INSERT INTO registration.place (name, address, city, created_date, latitude, longitude, origin, visibility, merged_into_id) "
                                    + "VALUES ('Google Child', 'Rua Child', 'Canela', DATE '2026-01-02', -29.35970, -50.83550, 'GOOGLE', 'PUBLISHED', "
                                    + seedId
                                    + ") RETURNING id");

            // action
            NearbyV2PostgresSupport.migrateTo("47");

            // validation
            assertEquals(1, countById(connection, childId));
            assertEquals(String.valueOf(seedId), mergedIntoById(connection, childId));
            assertEquals("PUBLISHED", text(connection, childId, "visibility"));
            assertEquals(1, countById(connection, seedId));
            assertEquals("PUBLISHED", text(connection, seedId, "visibility"));
            assertEquals(0, countPlace(connection, TEST_PLACE_ID));
        }
    }

    @Test
    @DisplayName("V47 keeps a recommended Google survivor that inherited the test id")
    void v47KeepsRecommendedGoogleSurvivorThatInheritedTestId() throws Exception {
        // cenary
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("46");
        try (Connection connection = open()) {
            long seedId = placeId(connection, TEST_PLACE_ID);
            long survivorId =
                    insertReturning(
                            connection,
                            "INSERT INTO registration.place (name, address, city, created_date, latitude, longitude, origin, visibility, status, start_recommendation, end_recommendation) "
                                    + "VALUES ('Sponsored Canela', 'Rua Sponsored 1', 'Canela', DATE '2026-01-02', -29.36040, -50.83620, 'GOOGLE', 'PUBLISHED', TRUE, DATE '2026-01-02', DATE '2026-02-02') RETURNING id");
            moveTestIdOntoSurvivor(connection, seedId, survivorId);

            // action
            NearbyV2PostgresSupport.migrateTo("47");

            // validation
            assertEquals(1, countById(connection, survivorId));
            assertEquals("Sponsored Canela", text(connection, survivorId, "name"));
            assertEquals("PUBLISHED", text(connection, survivorId, "visibility"));
            assertNull(googlePlaceId(connection, survivorId));
            assertEquals(1, countById(connection, seedId));
            assertEquals(String.valueOf(survivorId), mergedIntoById(connection, seedId));
            assertEquals(
                    0,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place WHERE name = 'Space Adventure Canela' AND (visibility IS NULL OR visibility = 'PUBLISHED') AND merged_into_id IS NULL"));
        }
    }

    @Test
    @DisplayName("V47 keeps Fonte without a Google id after it inherited the test id")
    void v47KeepsFonteWithoutGoogleIdThatInheritedTestId() throws Exception {
        // cenary
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("46");
        try (Connection connection = open()) {
            long seedId = placeId(connection, TEST_PLACE_ID);
            long fonteId = placeId(connection, "ChIJsdUuyRc1GZURg7Hy1kfaAeU");
            MigrationSupport.execute(
                    connection,
                    "UPDATE registration.place SET google_place_id = NULL WHERE id = " + fonteId);
            moveTestIdOntoSurvivor(connection, seedId, fonteId);

            // action
            NearbyV2PostgresSupport.migrateTo("47");

            // validation
            assertEquals(1, countById(connection, fonteId));
            assertEquals("Fonte do Amor Eterno", text(connection, fonteId, "name"));
            assertEquals("PUBLISHED", text(connection, fonteId, "visibility"));
            assertNull(googlePlaceId(connection, fonteId));
            assertEquals(1, countById(connection, seedId));
            assertEquals(String.valueOf(fonteId), mergedIntoById(connection, seedId));
            assertEquals(
                    0,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place WHERE name = 'Space Adventure Canela' AND (visibility IS NULL OR visibility = 'PUBLISHED') AND merged_into_id IS NULL"));
        }
    }

    @Test
    @DisplayName("V47 keeps a drifted seed that still holds the test Google id")
    void v47KeepsDriftedSeedHoldingTestGoogleId() throws Exception {
        // cenary
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("46");
        try (Connection connection = open()) {
            long seedId = placeId(connection, TEST_PLACE_ID);
            MigrationSupport.execute(
                    connection,
                    "UPDATE registration.place SET name = 'Space Adventure Drift', address = 'Rua Drift 1' WHERE id = "
                            + seedId);

            // action
            NearbyV2PostgresSupport.migrateTo("47");

            // validation
            assertEquals(1, countById(connection, seedId));
            assertEquals("Space Adventure Drift", text(connection, seedId, "name"));
            assertEquals("PUBLISHED", text(connection, seedId, "visibility"));
            assertNull(googlePlaceId(connection, seedId));
            assertEquals(0, countPlace(connection, TEST_PLACE_ID));
            for (String keptId : KEPT_V21_IDS) {
                assertEquals(1, countPlace(connection, keptId));
            }
        }
    }

    @Test
    @DisplayName("V47 keeps a V21 identity survivor that absorbed a drifted seed")
    void v47KeepsIdentitySurvivorThatAbsorbedDriftedSeed() throws Exception {
        // cenary
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("46");
        try (Connection connection = open()) {
            long seedId = placeId(connection, TEST_PLACE_ID);
            long survivorId =
                    insertReturning(
                            connection,
                            "INSERT INTO registration.place (name, address, city, created_date, latitude, longitude, origin, visibility) "
                                    + "VALUES ('Space Adventure Canela', 'Av. Ernani Kroeff Fleck, 960 - Vila Suica, Canela - RS, 95684-180', 'Canela', DATE '2024-01-01', -29.35963, -50.83543, 'GOOGLE', 'PUBLISHED') RETURNING id");
            MigrationSupport.execute(
                    connection,
                    "UPDATE registration.place SET name = 'Drifted Seed', address = 'Rua Drift' WHERE id = "
                            + seedId);
            moveTestIdOntoSurvivor(connection, seedId, survivorId);

            // action
            NearbyV2PostgresSupport.migrateTo("47");

            // validation
            assertEquals(1, countById(connection, survivorId));
            assertEquals("PUBLISHED", text(connection, survivorId, "visibility"));
            assertNull(googlePlaceId(connection, survivorId));
            assertEquals(1, countById(connection, seedId));
            assertEquals(String.valueOf(survivorId), mergedIntoById(connection, seedId));
            assertEquals("PUBLISHED", text(connection, seedId, "visibility"));
        }
    }

    @Test
    @DisplayName("V47 leaves a drifted seed and its Google child published")
    void v47LeavesDriftedSeedAndGoogleChildPublished() throws Exception {
        // cenary
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("46");
        try (Connection connection = open()) {
            long seedId = placeId(connection, TEST_PLACE_ID);
            long childId =
                    insertReturning(
                            connection,
                            "INSERT INTO registration.place (name, address, city, created_date, latitude, longitude, origin, visibility, merged_into_id) "
                                    + "VALUES ('Google Child', 'Rua Child', 'Canela', DATE '2026-01-02', -29.35970, -50.83550, 'GOOGLE', 'PUBLISHED', "
                                    + seedId
                                    + ") RETURNING id");
            MigrationSupport.execute(
                    connection,
                    "UPDATE registration.place SET name = 'Drifted Seed', address = 'Rua Drift' WHERE id = "
                            + seedId);

            // action
            NearbyV2PostgresSupport.migrateTo("47");

            // validation
            assertEquals(1, countById(connection, seedId));
            assertEquals("PUBLISHED", text(connection, seedId, "visibility"));
            assertEquals(1, countById(connection, childId));
            assertEquals("PUBLISHED", text(connection, childId, "visibility"));
            assertEquals(String.valueOf(seedId), mergedIntoById(connection, childId));
            assertNull(googlePlaceId(connection, seedId));
        }
    }

    @Test
    @DisplayName("V47 deletes the intact V21 seed when no row is absorbed")
    void v47DeletesIntactSeedWithoutAbsorbedRows() throws Exception {
        // cenary
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("46");
        try (Connection connection = open()) {
            long seedId = placeId(connection, TEST_PLACE_ID);

            // action
            NearbyV2PostgresSupport.migrateTo("47");

            // validation
            assertEquals(0, countById(connection, seedId));
            assertEquals(0, countPlace(connection, TEST_PLACE_ID));
        }
    }

    @Test
    @DisplayName("V47 keeps a V21 identity survivor that absorbed a fully drifted seed")
    void v47KeepsIdentitySurvivorThatAbsorbedFullyDriftedSeed() throws Exception {
        // cenary
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("46");
        try (Connection connection = open()) {
            long seedId = placeId(connection, TEST_PLACE_ID);
            long survivorId =
                    insertReturning(
                            connection,
                            "INSERT INTO registration.place (name, address, city, created_date, latitude, longitude, origin, visibility) "
                                    + "VALUES ('Space Adventure Canela', 'Av. Ernani Kroeff Fleck, 960 - Vila Suica, Canela - RS, 95684-180', 'Canela', DATE '2024-01-01', -29.35963, -50.83543, 'GOOGLE', 'PUBLISHED') RETURNING id");
            MigrationSupport.execute(
                    connection,
                    "UPDATE registration.place SET name = 'Drifted Seed', address = 'Rua Drift', latitude = -29.35000, longitude = -50.83000 WHERE id = "
                            + seedId);
            moveTestIdOntoSurvivor(connection, seedId, survivorId);

            // action
            NearbyV2PostgresSupport.migrateTo("47");

            // validation
            assertEquals(1, countById(connection, survivorId));
            assertEquals("PUBLISHED", text(connection, survivorId, "visibility"));
            assertNull(googlePlaceId(connection, survivorId));
            assertEquals(1, countById(connection, seedId));
            assertEquals("PUBLISHED", text(connection, seedId, "visibility"));
            assertEquals(String.valueOf(survivorId), mergedIntoById(connection, seedId));
        }
    }

    @Test
    @DisplayName("V47 keeps a real holder that only has the test Google link")
    void v47KeepsLonelyRealHolderOfTestGoogleId() throws Exception {
        // cenary
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("46");
        try (Connection connection = open()) {
            long seedId = placeId(connection, TEST_PLACE_ID);
            long lonelyId =
                    insertReturning(
                            connection,
                            "INSERT INTO registration.place (name, address, city, created_date, latitude, longitude, origin, visibility) "
                                    + "VALUES ('Lonely Real', 'Rua Lonely', 'Canela', DATE '2024-01-01', -29.36050, -50.83630, 'GOOGLE', 'PUBLISHED') RETURNING id");
            moveTestIdOntoSurvivor(connection, seedId, lonelyId);
            MigrationSupport.execute(
                    connection,
                    "UPDATE registration.place SET merged_into_id = NULL WHERE id = " + seedId);
            MigrationSupport.execute(
                    connection, "DELETE FROM registration.place WHERE id = " + seedId);

            // action
            NearbyV2PostgresSupport.migrateTo("47");

            // validation
            assertEquals(1, countById(connection, lonelyId));
            assertEquals("Lonely Real", text(connection, lonelyId, "name"));
            assertEquals("PUBLISHED", text(connection, lonelyId, "visibility"));
            assertNull(googlePlaceId(connection, lonelyId));
            assertEquals(
                    0,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_source_link WHERE source = 'GOOGLE' AND external_id = '"
                                    + TEST_PLACE_ID
                                    + "'"));
        }
    }

    @Test
    @DisplayName("V47 keeps a Google survivor with the V21 identity that inherited the test id")
    void v47KeepsExactIdentityGoogleSurvivor() throws Exception {
        // cenary
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("46");
        try (Connection connection = open()) {
            long seedId = placeId(connection, TEST_PLACE_ID);
            long survivorId =
                    insertReturning(
                            connection,
                            "INSERT INTO registration.place (name, address, city, created_date, latitude, longitude, origin, visibility) "
                                    + "VALUES ('Space Adventure Canela', 'Av. Ernani Kroeff Fleck, 960 - Vila Suica, Canela - RS, 95684-180', 'Canela', DATE '2024-01-01', -29.35963, -50.83543, 'GOOGLE', 'PUBLISHED') RETURNING id");
            insertPhoto(connection, survivorId, "identity-survivor-photo");
            moveTestIdOntoSurvivor(connection, seedId, survivorId);

            // action
            NearbyV2PostgresSupport.migrateTo("47");

            // validation
            assertEquals(1, countById(connection, survivorId));
            assertEquals("Space Adventure Canela", text(connection, survivorId, "name"));
            assertNull(googlePlaceId(connection, survivorId));
            assertEquals("PUBLISHED", text(connection, survivorId, "visibility"));
            assertEquals(
                    1,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_photos WHERE place_id = "
                                    + survivorId
                                    + " AND photo_reference = 'identity-survivor-photo'"));
        }
    }

    @Test
    @DisplayName("V47 keeps every real row in a seed to mid to root chain")
    void v47KeepsSeedMidRootChain() throws Exception {
        // cenary
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("46");
        try (Connection connection = open()) {
            long seedId = placeId(connection, TEST_PLACE_ID);
            long midId =
                    insertReturning(
                            connection,
                            "INSERT INTO registration.place (name, address, city, created_date, latitude, longitude, origin, visibility) "
                                    + "VALUES ('Chain Mid', 'Rua Mid', 'Canela', DATE '2024-01-01', -29.36100, -50.83700, 'OSM', 'PUBLISHED') RETURNING id");
            long rootId =
                    insertReturning(
                            connection,
                            "INSERT INTO registration.place (name, address, city, created_date, latitude, longitude, origin, visibility) "
                                    + "VALUES ('Chain Root', 'Rua Root', 'Canela', DATE '2024-01-01', -29.36200, -50.83800, 'OSM', 'PUBLISHED') RETURNING id");
            MigrationSupport.execute(
                    connection,
                    "UPDATE registration.place SET google_place_id = NULL, merged_into_id = "
                            + midId
                            + " WHERE id = "
                            + seedId);
            MigrationSupport.execute(
                    connection,
                    "UPDATE registration.place SET merged_into_id = "
                            + rootId
                            + " WHERE id = "
                            + midId);
            MigrationSupport.execute(
                    connection,
                    "UPDATE registration.place SET google_place_id = '"
                            + TEST_PLACE_ID
                            + "' WHERE id = "
                            + rootId);
            MigrationSupport.execute(
                    connection,
                    "UPDATE registration.place_source_link SET place_id = "
                            + rootId
                            + " WHERE source = 'GOOGLE' AND external_id = '"
                            + TEST_PLACE_ID
                            + "'");

            // action
            NearbyV2PostgresSupport.migrateTo("47");

            // validation
            assertEquals(1, countById(connection, seedId));
            assertEquals("PUBLISHED", text(connection, seedId, "visibility"));
            assertEquals(1, countById(connection, midId));
            assertEquals(1, countById(connection, rootId));
            assertEquals("Chain Root", text(connection, rootId, "name"));
            assertNull(googlePlaceId(connection, rootId));
            assertEquals("PUBLISHED", text(connection, rootId, "visibility"));
            assertEquals(String.valueOf(rootId), mergedIntoById(connection, midId));
        }
    }

    @Test
    @DisplayName("V47 keeps Fonte and the later root in a seed chain")
    void v47KeepsSeedFonteRootChain() throws Exception {
        // cenary
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("46");
        try (Connection connection = open()) {
            long seedId = placeId(connection, TEST_PLACE_ID);
            long fonteId = placeId(connection, "ChIJsdUuyRc1GZURg7Hy1kfaAeU");
            long rootId =
                    insertReturning(
                            connection,
                            "INSERT INTO registration.place (name, address, city, created_date, latitude, longitude, origin, visibility) "
                                    + "VALUES ('Later Root', 'Rua Later', 'Gramado', DATE '2024-01-01', -29.37800, -50.87400, 'OSM', 'PUBLISHED') RETURNING id");
            MigrationSupport.execute(
                    connection,
                    "UPDATE registration.place SET google_place_id = NULL, merged_into_id = "
                            + fonteId
                            + " WHERE id = "
                            + seedId);
            MigrationSupport.execute(
                    connection,
                    "UPDATE registration.place SET merged_into_id = "
                            + rootId
                            + " WHERE id = "
                            + fonteId);
            MigrationSupport.execute(
                    connection,
                    "UPDATE registration.place SET google_place_id = '"
                            + TEST_PLACE_ID
                            + "' WHERE id = "
                            + rootId);

            // action
            NearbyV2PostgresSupport.migrateTo("47");

            // validation
            assertEquals(1, countById(connection, seedId));
            assertEquals("PUBLISHED", text(connection, seedId, "visibility"));
            assertEquals(1, countById(connection, fonteId));
            assertEquals(1, countById(connection, rootId));
            assertEquals("Fonte do Amor Eterno", text(connection, fonteId, "name"));
            assertEquals(String.valueOf(rootId), mergedIntoById(connection, fonteId));
            assertNull(googlePlaceId(connection, rootId));
            assertEquals("PUBLISHED", text(connection, rootId, "visibility"));
        }
    }

    @Test
    @DisplayName("V47 does not move OSM or Tripadvisor rows between two children")
    void v47KeepsTwoChildrenOwnDependents() throws Exception {
        // cenary
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("46");
        try (Connection connection = open()) {
            long seedId = placeId(connection, TEST_PLACE_ID);
            long lowId =
                    insertReturning(
                            connection,
                            "INSERT INTO registration.place (name, address, city, created_date, latitude, longitude, origin, visibility, merged_into_id) "
                                    + "VALUES ('Child Low', 'Rua Low', 'Canela', DATE '2026-01-02', -29.35970, -50.83550, 'OSM', 'PUBLISHED', "
                                    + seedId
                                    + ") RETURNING id");
            long highId =
                    insertReturning(
                            connection,
                            "INSERT INTO registration.place (name, address, city, created_date, latitude, longitude, origin, visibility, merged_into_id) "
                                    + "VALUES ('Child High', 'Rua High', 'Canela', DATE '2026-01-03', -29.35980, -50.83560, 'OSM', 'PUBLISHED', "
                                    + seedId
                                    + ") RETURNING id");
            MigrationSupport.execute(
                    connection,
                    "INSERT INTO registration.place_source_link (place_id, source, external_id) VALUES ("
                            + lowId
                            + ", 'OSM', 'osm-child-low')");
            MigrationSupport.execute(
                    connection,
                    "INSERT INTO registration.place_source_link (place_id, source, external_id) VALUES ("
                            + highId
                            + ", 'OSM', 'osm-child-high')");
            MigrationSupport.execute(
                    connection,
                    "INSERT INTO registration.place_tripadvisor_mapping (place_id, tripadvisor_location_id, origin) VALUES ("
                            + lowId
                            + ", 'ta-child-low', 'OSM')");
            MigrationSupport.execute(
                    connection,
                    "INSERT INTO registration.place_tripadvisor_mapping (place_id, tripadvisor_location_id, origin) VALUES ("
                            + highId
                            + ", 'ta-child-high', 'OSM')");

            // action
            NearbyV2PostgresSupport.migrateTo("47");

            // validation
            assertEquals(1, countById(connection, seedId));
            assertEquals("PUBLISHED", text(connection, seedId, "visibility"));
            assertEquals(String.valueOf(seedId), mergedIntoById(connection, lowId));
            assertEquals(String.valueOf(seedId), mergedIntoById(connection, highId));
            assertEquals(
                    1,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_source_link WHERE place_id = "
                                    + lowId
                                    + " AND external_id = 'osm-child-low'"));
            assertEquals(
                    1,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_source_link WHERE place_id = "
                                    + highId
                                    + " AND external_id = 'osm-child-high'"));
            assertEquals(
                    1,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_tripadvisor_mapping WHERE place_id = "
                                    + lowId
                                    + " AND tripadvisor_location_id = 'ta-child-low'"));
            assertEquals(
                    1,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_tripadvisor_mapping WHERE place_id = "
                                    + highId
                                    + " AND tripadvisor_location_id = 'ta-child-high'"));
        }
    }

    @Test
    @DisplayName("V47 hides a merged seed that still holds the test Google id")
    void v47HidesMergedSeedStillHoldingTestGoogleId() throws Exception {
        // cenary
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("46");
        try (Connection connection = open()) {
            long seedId = placeId(connection, TEST_PLACE_ID);
            long survivorId =
                    insertReturning(
                            connection,
                            "INSERT INTO registration.place (google_place_id, name, address, city, created_date, latitude, longitude, origin, visibility) "
                                    + "VALUES ('ChIJ-real-holder-96', 'Real Holder', 'Rua Holder', 'Canela', DATE '2024-01-01', -29.36020, -50.83610, 'GOOGLE', 'PUBLISHED') RETURNING id");
            MigrationSupport.execute(
                    connection,
                    "UPDATE registration.place SET merged_into_id = "
                            + survivorId
                            + " WHERE id = "
                            + seedId);

            // action
            NearbyV2PostgresSupport.migrateTo("47");

            // validation
            assertEquals(1, countById(connection, seedId));
            assertEquals("PUBLISHED", text(connection, seedId, "visibility"));
            assertEquals(String.valueOf(survivorId), mergedIntoById(connection, seedId));
            assertEquals(1, countById(connection, survivorId));
            assertEquals("ChIJ-real-holder-96", googlePlaceId(connection, survivorId));
            assertEquals("PUBLISHED", text(connection, survivorId, "visibility"));
            assertEquals(0, countPlace(connection, TEST_PLACE_ID));
        }
    }

    @Test
    @DisplayName("V47 keeps a real holder when the absorbed seed fields drifted")
    void v47KeepsRealHolderWhenAbsorbedSeedDrifted() throws Exception {
        // cenary
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("46");
        try (Connection connection = open()) {
            long seedId = placeId(connection, TEST_PLACE_ID);
            long survivorId =
                    insertReturning(
                            connection,
                            "INSERT INTO registration.place (name, address, city, created_date, latitude, longitude, origin, visibility) "
                                    + "VALUES ('Real Canela Park', 'Rua Real 10', 'Canela', DATE '2024-01-01', -29.36010, -50.83600, 'OSM', 'PUBLISHED') RETURNING id");
            MigrationSupport.execute(
                    connection,
                    "INSERT INTO registration.place_source_link (place_id, source, external_id) VALUES ("
                            + survivorId
                            + ", 'OSM', 'osm-real-park')");
            MigrationSupport.execute(
                    connection,
                    "UPDATE registration.place SET name = 'Drifted Seed', address = 'Rua Drift', google_place_id = NULL, merged_into_id = "
                            + survivorId
                            + " WHERE id = "
                            + seedId);
            MigrationSupport.execute(
                    connection,
                    "UPDATE registration.place SET google_place_id = '"
                            + TEST_PLACE_ID
                            + "' WHERE id = "
                            + survivorId);

            // action
            NearbyV2PostgresSupport.migrateTo("47");

            // validation
            assertEquals(1, countById(connection, seedId));
            assertEquals("PUBLISHED", text(connection, seedId, "visibility"));
            assertEquals(String.valueOf(survivorId), mergedIntoById(connection, seedId));
            assertEquals(1, countById(connection, survivorId));
            assertEquals("Real Canela Park", text(connection, survivorId, "name"));
            assertEquals("PUBLISHED", text(connection, survivorId, "visibility"));
            assertNull(googlePlaceId(connection, survivorId));
            assertEquals(
                    1,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_source_link WHERE place_id = "
                                    + survivorId
                                    + " AND external_id = 'osm-real-park'"));
            assertEquals(
                    0,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_source_link WHERE place_id = "
                                    + seedId
                                    + " AND external_id = 'osm-real-park'"));
        }
    }

    private static void insertDependents(Connection connection, long testPlaceId) throws Exception {
        long userId =
                insertReturning(
                        connection,
                        "INSERT INTO registration.\"user\" (name, email) VALUES ('Saved', 'saved-96@voy.test') RETURNING id");
        long curatorId =
                insertReturning(
                        connection,
                        "INSERT INTO registration.curator (user_id) VALUES ("
                                + userId
                                + ") RETURNING id");
        MigrationSupport.execute(
                connection,
                "INSERT INTO registration.place_curation (place_id, curator_id, verdict) VALUES ("
                        + testPlaceId
                        + ", "
                        + curatorId
                        + ", 'LOCAL')");
        MigrationSupport.execute(
                connection,
                "INSERT INTO registration.place_tripadvisor_mapping (place_id, tripadvisor_location_id, origin) VALUES ("
                        + testPlaceId
                        + ", 'ta-96', 'GOOGLE')");
        long otherId = placeId(connection, "ChIJsdUuyRc1GZURg7Hy1kfaAeU");
        long low = Math.min(testPlaceId, otherId);
        long high = Math.max(testPlaceId, otherId);
        MigrationSupport.execute(
                connection,
                "INSERT INTO registration.place_dedup_candidate (place_a_id, place_b_id, place_low_id, place_high_id, score, state) VALUES ("
                        + testPlaceId
                        + ", "
                        + otherId
                        + ", "
                        + low
                        + ", "
                        + high
                        + ", 0.900, 'OPEN')");
        MigrationSupport.execute(
                connection,
                "INSERT INTO registration.place_photos (place_id, photo_reference) VALUES ("
                        + testPlaceId
                        + ", 'photo-96')");
        MigrationSupport.execute(
                connection,
                "INSERT INTO registration.user_saved_places (user_id, place_id) VALUES ("
                        + userId
                        + ", "
                        + testPlaceId
                        + ")");
        MigrationSupport.execute(
                connection,
                "INSERT INTO registration.place (google_place_id, name, address, created_date, latitude, longitude, origin, visibility, merged_into_id) VALUES ("
                        + "'ChIJ-merged-into-test-place', 'Merged Child', 'Rua', DATE '2026-01-01', -29.37, -50.87, 'GOOGLE', 'PUBLISHED', "
                        + testPlaceId
                        + ")");
    }

    private static Connection open() throws Exception {
        return DriverManager.getConnection(
                NearbyV2PostgresSupport.jdbcUrl(),
                NearbyV2PostgresSupport.username(),
                NearbyV2PostgresSupport.password());
    }

    private static long placeId(Connection connection, String googlePlaceId) throws Exception {
        return Long.parseLong(
                scalar(
                        connection,
                        "SELECT id FROM registration.place WHERE google_place_id = '"
                                + googlePlaceId
                                + "'"));
    }

    private static int countById(Connection connection, long placeId) throws Exception {
        return count(connection, "SELECT COUNT(*) FROM registration.place WHERE id = " + placeId);
    }

    private static String text(Connection connection, long placeId, String column)
            throws Exception {
        return scalar(
                connection, "SELECT " + column + " FROM registration.place WHERE id = " + placeId);
    }

    private static String googlePlaceId(Connection connection, long placeId) throws Exception {
        return text(connection, placeId, "google_place_id");
    }

    private static int countPlace(Connection connection, String googlePlaceId) throws Exception {
        return count(
                connection,
                "SELECT COUNT(*) FROM registration.place WHERE google_place_id = '"
                        + googlePlaceId
                        + "'");
    }

    private static String scalar(Connection connection, String sql) throws Exception {
        try (var statement = connection.createStatement();
                ResultSet rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getString(1);
        }
    }

    private static void insertPhoto(Connection connection, long placeId, String reference)
            throws Exception {
        MigrationSupport.execute(
                connection,
                "INSERT INTO registration.place_photos (place_id, photo_reference) VALUES ("
                        + placeId
                        + ", '"
                        + reference
                        + "')");
    }

    private static void moveTestIdOntoSurvivor(Connection connection, long seedId, long survivorId)
            throws Exception {
        MigrationSupport.execute(
                connection,
                "UPDATE registration.place SET google_place_id = NULL, merged_into_id = "
                        + survivorId
                        + " WHERE id = "
                        + seedId);
        MigrationSupport.execute(
                connection,
                "UPDATE registration.place SET google_place_id = '"
                        + TEST_PLACE_ID
                        + "' WHERE id = "
                        + survivorId);
        MigrationSupport.execute(
                connection,
                "UPDATE registration.place_source_link SET place_id = "
                        + survivorId
                        + " WHERE source = 'GOOGLE' AND external_id = '"
                        + TEST_PLACE_ID
                        + "'");
    }

    private static String mergedIntoById(Connection connection, long placeId) throws Exception {
        return mergedIntoWhere(connection, "id = " + placeId);
    }

    private static String mergedInto(Connection connection, String googlePlaceId) throws Exception {
        return mergedIntoWhere(connection, "google_place_id = '" + googlePlaceId + "'");
    }

    private static String mergedIntoWhere(Connection connection, String where) throws Exception {
        return scalar(connection, "SELECT merged_into_id FROM registration.place WHERE " + where);
    }

    private static int count(Connection connection, String sql) throws Exception {
        try (var statement = connection.createStatement();
                ResultSet rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getInt(1);
        }
    }

    private static long insertReturning(Connection connection, String sql) throws Exception {
        try (var statement = connection.createStatement();
                ResultSet rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getLong(1);
        }
    }
}
