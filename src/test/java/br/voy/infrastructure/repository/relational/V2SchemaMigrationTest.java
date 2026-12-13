package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.sql.Connection;
import java.sql.Date;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class V2SchemaMigrationTest {

    @Test
    @DisplayName("V23 through V29 keep every V1 place and mark it GOOGLE")
    void inheritsV1RowsAsGoogle() throws Exception {
        String url =
                "jdbc:h2:mem:v23inherit;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        try (Connection connection = DriverManager.getConnection(url, "sa", "")) {
            MigrationSupport.execute(connection, "CREATE SCHEMA IF NOT EXISTS registration");
            MigrationSupport.execute(
                    connection,
                    "CREATE TABLE registration.\"user\" (id bigserial primary key, name varchar(30))");
            MigrationSupport.execute(
                    connection,
                    "CREATE TABLE registration.place ("
                            + "id bigserial primary key, google_place_id varchar(255), name varchar(120), "
                            + "created_date date, latitude double precision, longitude double precision)");
            insert(connection, "ChIJ-kept", LocalDate.of(2026, 1, 1));
            insert(connection, "ChIJ-nodate", null);
            assertEquals(2, count(connection));

            MigrationSupport.apply(connection, "V23__v2_place_provenance.sql");
            MigrationSupport.apply(connection, "V24__create_place_source_link.sql");
            MigrationSupport.apply(connection, "V25__create_destination_quota_hotspot.sql");
            MigrationSupport.apply(connection, "V26__create_place_dedup_candidate.sql");
            MigrationSupport.apply(connection, "V27__create_curator.sql");
            MigrationSupport.apply(connection, "V28__add_local_score.sql");
            MigrationSupport.apply(connection, "V29__seed_destination_quota_gramado_canela.sql");

            assertEquals(2, count(connection));
            assertEquals("ChIJ-kept", googleId(connection, 1));
            assertEquals("GOOGLE", origin(connection, 1));
            assertEquals("GOOGLE", origin(connection, 2));
            assertFalse(flag(connection, 1, "is_local"));
            assertFalse(flag(connection, 1, "em_observacao"));
            assertEquals("PUBLISHED", text(connection, 1, "visibility"));
            assertEquals(LocalDate.of(2026, 1, 1), date(connection, 1, "google_synced_at"));
            assertEquals(LocalDate.of(2026, 1, 31), date(connection, 1, "google_expires_at"));
            assertNull(date(connection, 2, "google_expires_at"));
        }
    }

    private static void insert(Connection connection, String googleId, LocalDate created)
            throws Exception {
        try (var statement =
                connection.prepareStatement(
                        "INSERT INTO registration.place (google_place_id, name, created_date, latitude, longitude) "
                                + "VALUES (?, 'Cafe', ?, 0, 0)")) {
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
        try (var statement = connection.createStatement();
                ResultSet rows =
                        statement.executeQuery("SELECT COUNT(*) FROM registration.place")) {
            rows.next();
            return rows.getInt(1);
        }
    }

    private static String googleId(Connection connection, long id) throws Exception {
        return text(connection, id, "google_place_id");
    }

    private static String origin(Connection connection, long id) throws Exception {
        return text(connection, id, "origin");
    }

    private static String text(Connection connection, long id, String column) throws Exception {
        try (var statement =
                connection.prepareStatement(
                        "SELECT " + column + " FROM registration.place WHERE id = ?")) {
            statement.setLong(1, id);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return rows.getString(1);
            }
        }
    }

    private static boolean flag(Connection connection, long id, String column) throws Exception {
        try (var statement =
                connection.prepareStatement(
                        "SELECT " + column + " FROM registration.place WHERE id = ?")) {
            statement.setLong(1, id);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return rows.getBoolean(1);
            }
        }
    }

    private static LocalDate date(Connection connection, long id, String column) throws Exception {
        try (var statement =
                connection.prepareStatement(
                        "SELECT " + column + " FROM registration.place WHERE id = ?")) {
            statement.setLong(1, id);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                Date value = rows.getDate(1);
                return value == null ? null : value.toLocalDate();
            }
        }
    }
}
