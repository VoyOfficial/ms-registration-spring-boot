package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Date;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RefreshDefaultRecommendedPlacesMigrationTest {

    private static final String SEED_ID = "ChIJsdUuyRc1GZURg7Hy1kfaAeU";
    private static final String OTHER_ID = "ChIJ-not-a-default";

    @Test
    @DisplayName("Should extend only a row whose end is still start plus one year")
    void shouldExtendOnlyTheOriginalOneYearSeed() throws Exception {
        LocalDate start = LocalDate.of(2025, 11, 15);
        LocalDate oneYearEnd = start.plusYears(1);
        LocalDate longerEnd = start.plusYears(3);
        String url =
                "jdbc:h2:mem:v22refresh;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";

        try (Connection connection = DriverManager.getConnection(url, "sa", "")) {
            try (var statement = connection.createStatement()) {
                statement.execute("CREATE SCHEMA IF NOT EXISTS registration");
                statement.execute(
                        "CREATE TABLE registration.place ("
                                + "google_place_id VARCHAR(255), "
                                + "start_recommendation DATE, "
                                + "end_recommendation DATE)");
            }
            insert(connection, SEED_ID, start, oneYearEnd);
            insert(connection, "ChIJkT12uPczGZURcExGzF48AoI", start, null);
            insert(connection, "ChIJSpaceAdvCanelaTest01", start, longerEnd);
            insert(connection, OTHER_ID, start, oneYearEnd);

            try (var statement = connection.createStatement()) {
                statement.execute(updateStatement());
            }

            LocalDate expected = LocalDate.now().plusYears(10);
            assertEquals(expected, endOf(connection, SEED_ID));
            assertNull(endOf(connection, "ChIJkT12uPczGZURcExGzF48AoI"));
            assertEquals(longerEnd, endOf(connection, "ChIJSpaceAdvCanelaTest01"));
            assertEquals(oneYearEnd, endOf(connection, OTHER_ID));
        }
    }

    private static void insert(
            Connection connection, String googlePlaceId, LocalDate start, LocalDate end)
            throws Exception {
        try (PreparedStatement statement =
                connection.prepareStatement(
                        "INSERT INTO registration.place"
                                + " (google_place_id, start_recommendation, end_recommendation)"
                                + " VALUES (?, ?, ?)")) {
            statement.setString(1, googlePlaceId);
            statement.setDate(2, Date.valueOf(start));
            if (end == null) {
                statement.setDate(3, null);
            } else {
                statement.setDate(3, Date.valueOf(end));
            }
            statement.executeUpdate();
        }
    }

    private static LocalDate endOf(Connection connection, String googlePlaceId) throws Exception {
        try (PreparedStatement statement =
                connection.prepareStatement(
                        "SELECT end_recommendation FROM registration.place"
                                + " WHERE google_place_id = ?")) {
            statement.setString(1, googlePlaceId);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                Date end = rows.getDate(1);
                return end == null ? null : end.toLocalDate();
            }
        }
    }

    private static String updateStatement() throws Exception {
        try (InputStream in =
                RefreshDefaultRecommendedPlacesMigrationTest.class.getResourceAsStream(
                        "/db/migration/V22__refresh_default_recommended_places.sql")) {
            String sql = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return sql.substring(sql.indexOf("UPDATE"));
        }
    }
}
