package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PlaceSourceLinkMigrationTest {

    @Test
    @DisplayName("Google ids become unique links and Tripadvisor stores only the location id")
    void googleLinksAreUniqueAndTripadvisorIsLinkOnly() throws Exception {
        String url =
                "jdbc:h2:mem:v24links;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        try (Connection connection = DriverManager.getConnection(url, "sa", "")) {
            MigrationSupport.execute(connection, "CREATE SCHEMA IF NOT EXISTS registration");
            MigrationSupport.execute(
                    connection,
                    "CREATE TABLE registration.place ("
                            + "id bigserial primary key, google_place_id varchar(255), created_date date)");
            MigrationSupport.execute(
                    connection,
                    "INSERT INTO registration.place (google_place_id, created_date) VALUES ('ChIJ-abc', DATE '2026-01-01')");
            MigrationSupport.apply(connection, "V23__v2_place_provenance.sql");
            MigrationSupport.apply(connection, "V24__create_place_source_link.sql");

            assertEquals(
                    1, count(connection, "SELECT COUNT(*) FROM registration.place_source_link"));
            assertEquals(
                    "GOOGLE",
                    text(connection, "SELECT source FROM registration.place_source_link"));
            assertEquals(
                    "ChIJ-abc",
                    text(connection, "SELECT external_id FROM registration.place_source_link"));
            assertEquals(
                    "ChIJ-abc", text(connection, "SELECT google_place_id FROM registration.place"));

            assertThrows(
                    SQLException.class,
                    () ->
                            MigrationSupport.execute(
                                    connection,
                                    "INSERT INTO registration.place_source_link (place_id, source, external_id) "
                                            + "VALUES (1, 'OSM', 'node/123'), (1, 'OSM', 'node/123')"));

            MigrationSupport.execute(
                    connection,
                    "INSERT INTO registration.place_source_link (place_id, source, external_id) "
                            + "VALUES (1, 'TRIPADVISOR', 'd123456')");
            assertEquals(
                    1,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_source_link WHERE source = 'TRIPADVISOR'"));
            assertTrue(noTripadvisorContentColumn(connection));
        }
    }

    private static boolean noTripadvisorContentColumn(Connection connection) throws Exception {
        try (var statement = connection.createStatement();
                ResultSet rows =
                        statement.executeQuery(
                                "SELECT COUNT(*) FROM information_schema.columns "
                                        + "WHERE table_schema = 'registration' AND table_name = 'place' "
                                        + "AND LOWER(column_name) LIKE '%tripadvisor%'")) {
            rows.next();
            return rows.getInt(1) == 0;
        }
    }

    private static int count(Connection connection, String sql) throws Exception {
        try (var statement = connection.createStatement();
                ResultSet rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getInt(1);
        }
    }

    private static String text(Connection connection, String sql) throws Exception {
        try (var statement = connection.createStatement();
                ResultSet rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getString(1);
        }
    }
}
