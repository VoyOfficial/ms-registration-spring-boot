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

            NearbyV2PostgresSupport.migrateTo("47");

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
