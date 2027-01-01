package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class V47PhotoCheckedAtMigrationTest {

    @Test
    @DisplayName("V47 adds photo_checked_at on top of V46")
    void addsPhotoCheckedAt() throws Exception {
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("46");
        try (Connection connection =
                DriverManager.getConnection(
                        NearbyV2PostgresSupport.jdbcUrl(),
                        NearbyV2PostgresSupport.username(),
                        NearbyV2PostgresSupport.password())) {
            assertEquals(0, columnCount(connection));
            NearbyV2PostgresSupport.migrateTo("47");
            assertEquals(1, columnCount(connection));
            try (var statement = connection.createStatement();
                    ResultSet rows =
                            statement.executeQuery(
                                    "SELECT version FROM flyway_schema_history WHERE success = true ORDER BY installed_rank")) {
                boolean saw46 = false;
                boolean saw47 = false;
                while (rows.next()) {
                    String version = rows.getString(1);
                    if ("46".equals(version)) {
                        saw46 = true;
                    }
                    if ("47".equals(version)) {
                        saw47 = true;
                    }
                }
                assertTrue(saw46);
                assertTrue(saw47);
            }
        }
    }

    private static int columnCount(Connection connection) throws Exception {
        try (var statement = connection.createStatement();
                ResultSet rows =
                        statement.executeQuery(
                                "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = 'registration' AND table_name = 'place' AND column_name = 'photo_checked_at'")) {
            rows.next();
            return rows.getInt(1);
        }
    }
}
