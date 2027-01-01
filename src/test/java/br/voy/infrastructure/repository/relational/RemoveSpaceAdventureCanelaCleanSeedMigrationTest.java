package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RemoveSpaceAdventureCanelaCleanSeedMigrationTest {

    private static final String TEST_PLACE_ID = "ChIJSpaceAdvCanelaTest01";

    @Test
    @DisplayName("V47 deletes the intact V21 seed when no row is absorbed")
    void v47DeletesIntactSeedWithoutAbsorbedRows() throws Exception {
        // cenary
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("46");
        try (Connection connection = open()) {
            long seedId = placeId(connection);

            // action
            NearbyV2PostgresSupport.migrateTo("47");

            // validation
            assertEquals(0, countById(connection, seedId));
            assertEquals(0, countPlace(connection));
        }
    }

    @Test
    @DisplayName("V47 keeps a V21 identity survivor that absorbed a fully drifted seed")
    void v47KeepsIdentitySurvivorThatAbsorbedFullyDriftedSeed() throws Exception {
        // cenary
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("46");
        try (Connection connection = open()) {
            long seedId = placeId(connection);
            long survivorId =
                    insertReturning(
                            connection,
                            "INSERT INTO registration.place (name, address, city, created_date, latitude, longitude, origin, visibility) "
                                    + "VALUES ('Space Adventure Canela', 'Av. Ernani Kroeff Fleck, 960 - Vila Suica, Canela - RS, 95684-180', 'Canela', DATE '2024-01-01', -29.35963, -50.83543, 'GOOGLE', 'PUBLISHED') RETURNING id");
            MigrationSupport.execute(
                    connection,
                    "UPDATE registration.place SET name = 'Drifted Seed', address = 'Rua Drift', latitude = -29.35000, longitude = -50.83000, google_place_id = NULL, merged_into_id = "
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
            assertEquals(1, countById(connection, survivorId));
            assertEquals("PUBLISHED", visibility(connection, survivorId));
            assertNull(googlePlaceId(connection, survivorId));
            assertEquals(1, countById(connection, seedId));
            assertEquals("PUBLISHED", visibility(connection, seedId));
            assertEquals(String.valueOf(survivorId), mergedInto(connection, seedId));
        }
    }

    private static Connection open() throws Exception {
        return DriverManager.getConnection(
                NearbyV2PostgresSupport.jdbcUrl(),
                NearbyV2PostgresSupport.username(),
                NearbyV2PostgresSupport.password());
    }

    private static long placeId(Connection connection) throws Exception {
        try (PreparedStatement statement =
                connection.prepareStatement(
                        "SELECT id FROM registration.place WHERE google_place_id = ?")) {
            statement.setString(1, TEST_PLACE_ID);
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

    private static int countPlace(Connection connection) throws Exception {
        try (PreparedStatement statement =
                connection.prepareStatement(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id = ?")) {
            statement.setString(1, TEST_PLACE_ID);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return rows.getInt(1);
            }
        }
    }

    private static String visibility(Connection connection, long placeId) throws Exception {
        try (PreparedStatement statement =
                connection.prepareStatement(
                        "SELECT visibility FROM registration.place WHERE id = ?")) {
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

    private static String mergedInto(Connection connection, long placeId) throws Exception {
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

    private static long insertReturning(Connection connection, String sql) throws Exception {
        try (var statement = connection.createStatement();
                ResultSet rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getLong(1);
        }
    }
}
