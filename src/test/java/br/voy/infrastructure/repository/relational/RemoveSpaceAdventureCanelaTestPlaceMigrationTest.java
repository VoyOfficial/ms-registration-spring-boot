package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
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
            assertEquals(
                    0,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_curation WHERE place_id = "
                                    + testPlaceId));
            assertEquals(
                    0,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_tripadvisor_mapping WHERE place_id = "
                                    + testPlaceId));
            assertEquals(
                    0,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_dedup_candidate WHERE place_a_id = "
                                    + testPlaceId
                                    + " OR place_b_id = "
                                    + testPlaceId
                                    + " OR place_low_id = "
                                    + testPlaceId
                                    + " OR place_high_id = "
                                    + testPlaceId));
            assertEquals(
                    0,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_photos WHERE place_id = "
                                    + testPlaceId));
            assertEquals(
                    0,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.user_saved_places WHERE place_id = "
                                    + testPlaceId));
            assertEquals(
                    0,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place WHERE merged_into_id = "
                                    + testPlaceId));
            assertNull(mergedInto(connection, "ChIJ-merged-into-test-place"));

            MigrationSupport.apply(connection, "V47__remove_space_adventure_canela_test_place.sql");
            assertEquals(0, countPlace(connection, TEST_PLACE_ID));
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
            MigrationSupport.execute(
                    connection,
                    "INSERT INTO registration.place_photos (place_id, photo_reference) VALUES ("
                            + survivorId
                            + ", 'survivor-photo-96')");
            MigrationSupport.execute(
                    connection,
                    "INSERT INTO registration.place_source_link (place_id, source, external_id) VALUES ("
                            + survivorId
                            + ", 'OSM', 'osm-real-canela-96')");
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

            // action
            NearbyV2PostgresSupport.migrateTo("47");

            // validation
            assertEquals(0, countById(connection, seedId));
            assertEquals(1, countById(connection, survivorId));
            assertEquals("Real Canela Park", text(connection, survivorId, "name"));
            assertEquals("Rua Real 10", text(connection, survivorId, "address"));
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
            assertEquals(0, countById(connection, seedId));
        }
    }

    @Test
    @DisplayName("V47 rehomes links moved onto the seed survivor")
    void v47RehomesLinksWhenSeedIsSurvivor() throws Exception {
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
            assertEquals(0, countById(connection, seedId));
            assertEquals(1, countById(connection, childId));
            assertNull(mergedIntoById(connection, childId));
            assertEquals(
                    1,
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
    @DisplayName("V47 deletes a drifted seed that still holds the test Google id")
    void v47DeletesDriftedSeedHoldingTestGoogleId() throws Exception {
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
            assertEquals(0, countById(connection, seedId));
            assertEquals(0, countPlace(connection, TEST_PLACE_ID));
            for (String keptId : KEPT_V21_IDS) {
                assertEquals(1, countPlace(connection, keptId));
            }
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
            MigrationSupport.execute(
                    connection,
                    "INSERT INTO registration.place_photos (place_id, photo_reference) VALUES ("
                            + survivorId
                            + ", 'identity-survivor-photo')");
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

            // action
            NearbyV2PostgresSupport.migrateTo("47");

            // validation
            assertEquals(0, countById(connection, seedId));
            assertEquals(1, countById(connection, survivorId));
            assertEquals("Space Adventure Canela", text(connection, survivorId, "name"));
            assertNull(googlePlaceId(connection, survivorId));
            assertEquals(
                    1,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_photos WHERE place_id = "
                                    + survivorId
                                    + " AND photo_reference = 'identity-survivor-photo'"));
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
        try (PreparedStatement statement =
                connection.prepareStatement(
                        "SELECT id FROM registration.place WHERE google_place_id = ?")) {
            statement.setString(1, googlePlaceId);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return rows.getLong(1);
            }
        }
    }

    private static int countById(Connection connection, long placeId) throws Exception {
        try (PreparedStatement statement =
                connection.prepareStatement(
                        "SELECT COUNT(*) FROM registration.place WHERE id = ?")) {
            statement.setLong(1, placeId);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return rows.getInt(1);
            }
        }
    }

    private static String text(Connection connection, long placeId, String column)
            throws Exception {
        try (PreparedStatement statement =
                connection.prepareStatement(
                        "SELECT " + column + " FROM registration.place WHERE id = ?")) {
            statement.setLong(1, placeId);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return rows.getString(1);
            }
        }
    }

    private static String googlePlaceId(Connection connection, long placeId) throws Exception {
        try (PreparedStatement statement =
                connection.prepareStatement(
                        "SELECT google_place_id FROM registration.place WHERE id = ?")) {
            statement.setLong(1, placeId);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return rows.getString(1);
            }
        }
    }

    private static int countPlace(Connection connection, String googlePlaceId) throws Exception {
        try (PreparedStatement statement =
                connection.prepareStatement(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = ?")) {
            statement.setString(1, googlePlaceId);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return rows.getInt(1);
            }
        }
    }

    private static String mergedIntoById(Connection connection, long placeId) throws Exception {
        try (PreparedStatement statement =
                connection.prepareStatement(
                        "SELECT merged_into_id FROM registration.place WHERE id = ?")) {
            statement.setLong(1, placeId);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                long value = rows.getLong(1);
                return rows.wasNull() ? null : String.valueOf(value);
            }
        }
    }

    private static String mergedInto(Connection connection, String googlePlaceId) throws Exception {
        try (PreparedStatement statement =
                connection.prepareStatement(
                        "SELECT merged_into_id FROM registration.place WHERE google_place_id = ?")) {
            statement.setString(1, googlePlaceId);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                long value = rows.getLong(1);
                return rows.wasNull() ? null : String.valueOf(value);
            }
        }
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
