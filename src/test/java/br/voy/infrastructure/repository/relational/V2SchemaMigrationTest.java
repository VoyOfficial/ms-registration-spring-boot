package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.Connection;
import java.sql.Date;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class V2SchemaMigrationTest {

    @Test
    @DisplayName("V26 through V42 keep every V1 place and mark it GOOGLE")
    void inheritsV1RowsAsGoogle() throws Exception {
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("25");
        try (Connection connection =
                DriverManager.getConnection(
                        NearbyV2PostgresSupport.jdbcUrl(),
                        NearbyV2PostgresSupport.username(),
                        NearbyV2PostgresSupport.password())) {
            insert(connection, "ChIJ-kept", LocalDate.of(2026, 1, 1));
            insert(connection, "ChIJ-nodate", null);
            int before = count(connection);

            NearbyV2PostgresSupport.migrateTo("42");

            assertEquals(before, count(connection));
            assertEquals(
                    0,
                    countWhere(
                            connection,
                            "SELECT COUNT(*) FROM registration.place WHERE origin IS DISTINCT FROM 'GOOGLE'"));
            assertEquals("ChIJ-kept", googleId(connection, googleRow(connection, "ChIJ-kept")));
            assertEquals("GOOGLE", origin(connection, googleRow(connection, "ChIJ-kept")));
            assertEquals("GOOGLE", origin(connection, googleRow(connection, "ChIJ-nodate")));
            long kept = googleRow(connection, "ChIJ-kept");
            assertFalse(flag(connection, kept, "is_local"));
            assertFalse(flag(connection, kept, "em_observacao"));
            assertEquals("PUBLISHED", text(connection, kept, "visibility"));
            assertEquals(LocalDate.of(2026, 1, 1), date(connection, kept, "google_synced_at"));
            assertEquals(LocalDate.of(2026, 1, 31), date(connection, kept, "google_expires_at"));
            assertNull(date(connection, googleRow(connection, "ChIJ-nodate"), "google_expires_at"));
            try (var statement = connection.createStatement();
                    ResultSet rows =
                            statement.executeQuery("SELECT COUNT(*) FROM registration.curator")) {
                rows.next();
                assertEquals(0, rows.getInt(1));
            }
        }
    }

    @Test
    @DisplayName("V42 keeps one photo per place reference and rejects a duplicate")
    void placePhotosAreUniquePerReference() throws Exception {
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("41");
        try (Connection connection =
                DriverManager.getConnection(
                        NearbyV2PostgresSupport.jdbcUrl(),
                        NearbyV2PostgresSupport.username(),
                        NearbyV2PostgresSupport.password())) {
            execute(
                    connection,
                    "INSERT INTO registration.place (google_place_id, name, address, created_date, latitude, longitude, origin, visibility) "
                            + "VALUES ('ChIJ-photo-unique', 'Cafe', 'Rua Cafe', DATE '2026-01-01', 0, 0, 'GOOGLE', 'PUBLISHED')");
            long placeId = googleRow(connection, "ChIJ-photo-unique");
            execute(
                    connection,
                    "INSERT INTO registration.place_photos (place_id, photo_reference) VALUES ("
                            + placeId
                            + ", 'dup-ref'), ("
                            + placeId
                            + ", 'dup-ref')");

            NearbyV2PostgresSupport.migrateTo("42");

            assertEquals(
                    1,
                    countWhere(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_photos WHERE place_id = "
                                    + placeId
                                    + " AND photo_reference = 'dup-ref'"));
            assertThrows(
                    SQLException.class,
                    () ->
                            execute(
                                    connection,
                                    "INSERT INTO registration.place_photos (place_id, photo_reference) VALUES ("
                                            + placeId
                                            + ", 'dup-ref')"));
        }
    }

    private static void insert(Connection connection, String googleId, LocalDate created)
            throws Exception {
        try (var statement =
                connection.prepareStatement(
                        "INSERT INTO registration.place (google_place_id, name, address, created_date, latitude, longitude) "
                                + "VALUES (?, 'Cafe', 'Rua Cafe', ?, 0, 0)")) {
            statement.setString(1, googleId);
            if (created == null) {
                statement.setDate(2, null);
            } else {
                statement.setDate(2, Date.valueOf(created));
            }
            statement.executeUpdate();
        }
    }

    private static int count(Connection connection) throws Exception {
        return countWhere(connection, "SELECT COUNT(*) FROM registration.place");
    }

    private static void execute(Connection connection, String sql) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    private static int countWhere(Connection connection, String sql) throws Exception {
        try (var statement = connection.createStatement();
                ResultSet rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getInt(1);
        }
    }

    private static long googleRow(Connection connection, String googleId) throws Exception {
        try (var statement =
                connection.prepareStatement(
                        "SELECT id FROM registration.place WHERE google_place_id = ?")) {
            statement.setString(1, googleId);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return rows.getLong(1);
            }
        }
    }

    private static String googleId(Connection connection, long id) throws Exception {
        return text(connection, id, "google_place_id");
    }

    private static String origin(Connection connection, long id) throws Exception {
        return text(connection, id, "origin");
    }

    private static String text(Connection connection, long id, String column) throws Exception {
        return read(connection, id, column, rows -> rows.getString(1));
    }

    private static boolean flag(Connection connection, long id, String column) throws Exception {
        return read(connection, id, column, rows -> rows.getBoolean(1));
    }

    private static LocalDate date(Connection connection, long id, String column) throws Exception {
        return read(
                connection,
                id,
                column,
                rows -> {
                    Date value = rows.getDate(1);
                    return value == null ? null : value.toLocalDate();
                });
    }

    private static <T> T read(Connection connection, long id, String column, ColumnReader<T> reader)
            throws Exception {
        try (var statement =
                connection.prepareStatement(
                        "SELECT " + column + " FROM registration.place WHERE id = ?")) {
            statement.setLong(1, id);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return reader.read(rows);
            }
        }
    }

    @FunctionalInterface
    private interface ColumnReader<T> {
        T read(ResultSet rows) throws Exception;
    }
}
