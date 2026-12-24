package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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
    @DisplayName("V26 through V45 keep every V1 place and mark it GOOGLE")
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

            NearbyV2PostgresSupport.migrateTo("45");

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

    @Test
    @DisplayName("V43 moves a merged Google id onto an empty survivor and stays unique")
    void v43MovesMergedGooglePlaceId() throws Exception {
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("42");
        try (Connection connection =
                DriverManager.getConnection(
                        NearbyV2PostgresSupport.jdbcUrl(),
                        NearbyV2PostgresSupport.username(),
                        NearbyV2PostgresSupport.password())) {
            execute(
                    connection,
                    "INSERT INTO registration.place (name, address, created_date, latitude, longitude, origin, visibility) "
                            + "VALUES ('Survivor', 'Rua', DATE '2026-01-01', -29.37, -50.87, 'OSM', 'PUBLISHED')");
            long survivor = idByName(connection, "Survivor");
            execute(
                    connection,
                    "INSERT INTO registration.place (google_place_id, name, address, created_date, latitude, longitude, origin, visibility, merged_into_id) "
                            + "VALUES ('ChIJ-v43-move', 'Absorbed', 'Rua', DATE '2026-01-01', -29.37, -50.87, 'GOOGLE', 'PUBLISHED', "
                            + survivor
                            + ")");
            long absorbed = googleRow(connection, "ChIJ-v43-move");
            execute(
                    connection,
                    "INSERT INTO registration.place (google_place_id, name, address, created_date, latitude, longitude, origin, visibility) "
                            + "VALUES ('ChIJ-v43-kept', 'Kept', 'Rua', DATE '2026-01-01', -29.38, -50.88, 'GOOGLE', 'PUBLISHED')");
            long kept = googleRow(connection, "ChIJ-v43-kept");
            execute(
                    connection,
                    "INSERT INTO registration.place (google_place_id, name, address, created_date, latitude, longitude, origin, visibility, merged_into_id) "
                            + "VALUES ('ChIJ-v43-second', 'Absorbed Two', 'Rua', DATE '2026-01-01', -29.37, -50.87, 'GOOGLE', 'PUBLISHED', "
                            + survivor
                            + ")");
            long second = googleRow(connection, "ChIJ-v43-second");

            NearbyV2PostgresSupport.migrateTo("43");

            assertEquals("ChIJ-v43-move", googleId(connection, survivor));
            assertNull(googleId(connection, absorbed));
            assertEquals("ChIJ-v43-second", googleId(connection, second));
            assertEquals("ChIJ-v43-kept", googleId(connection, kept));
            assertThrows(
                    SQLException.class,
                    () ->
                            execute(
                                    connection,
                                    "UPDATE registration.place SET google_place_id = 'ChIJ-v43-move' WHERE id = "
                                            + kept));
            rerun(connection, "V43__move_merged_google_place_id.sql");
            assertEquals("ChIJ-v43-move", googleId(connection, survivor));
            assertNull(googleId(connection, absorbed));
            assertEquals("ChIJ-v43-second", googleId(connection, second));
        }
    }

    @Test
    @DisplayName("V44 walks a merge chain and leaves a filled survivor untouched")
    void v44MovesChainedGooglePlaceId() throws Exception {
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("43");
        try (Connection connection =
                DriverManager.getConnection(
                        NearbyV2PostgresSupport.jdbcUrl(),
                        NearbyV2PostgresSupport.username(),
                        NearbyV2PostgresSupport.password())) {
            execute(
                    connection,
                    "INSERT INTO registration.place (name, address, created_date, latitude, longitude, origin, visibility) "
                            + "VALUES ('Root', 'Rua', DATE '2026-01-01', -29.37, -50.87, 'OSM', 'PUBLISHED')");
            long root = idByName(connection, "Root");
            execute(
                    connection,
                    "INSERT INTO registration.place (name, address, created_date, latitude, longitude, origin, visibility, merged_into_id) "
                            + "VALUES ('Mid', 'Rua', DATE '2026-01-01', -29.37, -50.87, 'OSM', 'PUBLISHED', "
                            + root
                            + ")");
            long mid = idByName(connection, "Mid");
            execute(
                    connection,
                    "INSERT INTO registration.place (google_place_id, name, address, created_date, latitude, longitude, origin, visibility, merged_into_id) "
                            + "VALUES ('ChIJ-v44-chain', 'Leaf', 'Rua', DATE '2026-01-01', -29.37, -50.87, 'GOOGLE', 'PUBLISHED', "
                            + mid
                            + ")");
            long leaf = googleRow(connection, "ChIJ-v44-chain");
            execute(
                    connection,
                    "INSERT INTO registration.place (google_place_id, name, address, created_date, latitude, longitude, origin, visibility) "
                            + "VALUES ('ChIJ-v44-filled', 'Filled', 'Rua', DATE '2026-01-01', -29.39, -50.89, 'OSM', 'PUBLISHED')");
            long filled = googleRow(connection, "ChIJ-v44-filled");
            execute(
                    connection,
                    "INSERT INTO registration.place (google_place_id, name, address, created_date, latitude, longitude, origin, visibility, merged_into_id) "
                            + "VALUES ('ChIJ-v44-held', 'Held', 'Rua', DATE '2026-01-01', -29.39, -50.89, 'GOOGLE', 'PUBLISHED', "
                            + filled
                            + ")");
            long held = googleRow(connection, "ChIJ-v44-held");

            NearbyV2PostgresSupport.migrateTo("44");

            assertEquals("ChIJ-v44-chain", googleId(connection, root));
            assertNull(googleId(connection, leaf));
            assertNull(googleId(connection, mid));
            assertEquals("ChIJ-v44-filled", googleId(connection, filled));
            assertEquals("ChIJ-v44-held", googleId(connection, held));
            rerun(connection, "V44__move_chained_merged_google_place_id.sql");
            assertEquals("ChIJ-v44-chain", googleId(connection, root));
            assertNull(googleId(connection, leaf));
            assertEquals("ChIJ-v44-held", googleId(connection, held));
        }
    }

    @Test
    @DisplayName("V45 moves a merged Google source link onto the survivor and stays idempotent")
    void v45MovesMergedGoogleSourceLink() throws Exception {
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("44");
        try (Connection connection =
                DriverManager.getConnection(
                        NearbyV2PostgresSupport.jdbcUrl(),
                        NearbyV2PostgresSupport.username(),
                        NearbyV2PostgresSupport.password())) {
            execute(
                    connection,
                    "INSERT INTO registration.place (google_place_id, name, address, created_date, latitude, longitude, origin, visibility) "
                            + "VALUES ('ChIJ-v45-link', 'Survivor', 'Rua', DATE '2026-01-01', -29.37, -50.87, 'OSM', 'PUBLISHED')");
            long survivor = googleRow(connection, "ChIJ-v45-link");
            execute(
                    connection,
                    "INSERT INTO registration.place (name, address, created_date, latitude, longitude, origin, visibility, merged_into_id) "
                            + "VALUES ('Absorbed', 'Rua', DATE '2026-01-01', -29.37, -50.87, 'GOOGLE', 'PUBLISHED', "
                            + survivor
                            + ")");
            long absorbed = idByName(connection, "Absorbed");
            execute(
                    connection,
                    "INSERT INTO registration.place_source_link (place_id, source, external_id, linked_at) VALUES ("
                            + absorbed
                            + ", 'GOOGLE', 'ChIJ-v45-link', CURRENT_TIMESTAMP)");

            NearbyV2PostgresSupport.migrateTo("45");

            assertEquals(survivor, linkPlace(connection, "ChIJ-v45-link"));
            rerun(connection, "V45__move_merged_google_source_link.sql");
            assertEquals(survivor, linkPlace(connection, "ChIJ-v45-link"));
        }
    }

    @Test
    @DisplayName("V45 follows merged_into_id to the unmerged survivor")
    void v45MovesChainedMergedGoogleSourceLink() throws Exception {
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("44");
        try (Connection connection =
                DriverManager.getConnection(
                        NearbyV2PostgresSupport.jdbcUrl(),
                        NearbyV2PostgresSupport.username(),
                        NearbyV2PostgresSupport.password())) {
            execute(
                    connection,
                    "INSERT INTO registration.place (google_place_id, name, address, created_date, latitude, longitude, origin, visibility) "
                            + "VALUES ('ChIJ-v45-chain', 'Root', 'Rua', DATE '2026-01-01', -29.37, -50.87, 'OSM', 'PUBLISHED')");
            long root = googleRow(connection, "ChIJ-v45-chain");
            execute(
                    connection,
                    "INSERT INTO registration.place (name, address, created_date, latitude, longitude, origin, visibility, merged_into_id) "
                            + "VALUES ('Mid Link', 'Rua', DATE '2026-01-01', -29.37, -50.87, 'OSM', 'PUBLISHED', "
                            + root
                            + ")");
            long mid = idByName(connection, "Mid Link");
            execute(
                    connection,
                    "INSERT INTO registration.place (name, address, created_date, latitude, longitude, origin, visibility, merged_into_id) "
                            + "VALUES ('Leaf Link', 'Rua', DATE '2026-01-01', -29.37, -50.87, 'GOOGLE', 'PUBLISHED', "
                            + mid
                            + ")");
            long leaf = idByName(connection, "Leaf Link");
            execute(
                    connection,
                    "INSERT INTO registration.place_source_link (place_id, source, external_id, linked_at) VALUES ("
                            + leaf
                            + ", 'GOOGLE', 'ChIJ-v45-chain', CURRENT_TIMESTAMP)");

            NearbyV2PostgresSupport.migrateTo("45");

            assertEquals(root, linkPlace(connection, "ChIJ-v45-chain"));
            rerun(connection, "V45__move_merged_google_source_link.sql");
            assertEquals(root, linkPlace(connection, "ChIJ-v45-chain"));
        }
    }

    private static long linkPlace(Connection connection, String externalId) throws Exception {
        try (var statement =
                connection.prepareStatement(
                        "SELECT place_id FROM registration.place_source_link WHERE source = 'GOOGLE' AND external_id = ?")) {
            statement.setString(1, externalId);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return rows.getLong(1);
            }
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

    private static void rerun(Connection connection, String fileName) throws Exception {
        String sql =
                Files.readString(
                        Path.of("src/main/resources/db/migration").resolve(fileName),
                        StandardCharsets.UTF_8);
        try (var statement = connection.createStatement()) {
            for (String part : sql.split(";")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty()) {
                    statement.execute(trimmed);
                }
            }
        }
    }

    private static long idByName(Connection connection, String name) throws Exception {
        try (var statement =
                connection.prepareStatement("SELECT id FROM registration.place WHERE name = ?")) {
            statement.setString(1, name);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return rows.getLong(1);
            }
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
