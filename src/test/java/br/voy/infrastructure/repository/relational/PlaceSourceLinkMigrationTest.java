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
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("25");
        try (Connection connection =
                DriverManager.getConnection(
                        NearbyV2PostgresSupport.jdbcUrl(),
                        NearbyV2PostgresSupport.username(),
                        NearbyV2PostgresSupport.password())) {
            MigrationSupport.execute(
                    connection,
                    "INSERT INTO registration.place (google_place_id, name, address, created_date, latitude, longitude) "
                            + "VALUES ('ChIJ-abc', 'Cafe', 'Rua Cafe', DATE '2026-01-01', 0, 0)");
            NearbyV2PostgresSupport.migrateTo("41");

            assertEquals(
                    1,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_source_link WHERE source = 'GOOGLE' AND external_id = 'ChIJ-abc'"));
            assertEquals(
                    "ChIJ-abc",
                    text(
                            connection,
                            "SELECT google_place_id FROM registration.place WHERE google_place_id = 'ChIJ-abc'"));

            long placeId =
                    count(
                            connection,
                            "SELECT id FROM registration.place WHERE google_place_id = 'ChIJ-abc'");
            MigrationSupport.execute(
                    connection,
                    "INSERT INTO registration.place_source_link (place_id, source, external_id) "
                            + "VALUES ("
                            + placeId
                            + ", 'OSM', 'node/123')");
            assertThrows(
                    SQLException.class,
                    () ->
                            MigrationSupport.execute(
                                    connection,
                                    "INSERT INTO registration.place_source_link (place_id, source, external_id) "
                                            + "VALUES ("
                                            + placeId
                                            + ", 'OSM', 'node/123')"));

            MigrationSupport.execute(
                    connection,
                    "INSERT INTO registration.place_tripadvisor_mapping "
                            + "(place_id, tripadvisor_location_id, origin) VALUES ("
                            + placeId
                            + ", 'd123456', 'OSM')");
            assertEquals(
                    1,
                    count(
                            connection,
                            "SELECT COUNT(*) FROM registration.place_tripadvisor_mapping WHERE tripadvisor_location_id = 'd123456'"));
            assertEquals(
                    0,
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
