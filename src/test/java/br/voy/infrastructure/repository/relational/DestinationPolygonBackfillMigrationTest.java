package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import br.voy.domain.entity.Destination;
import br.voy.domain.service.DestinationResolver;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DestinationPolygonBackfillMigrationTest {

    @Test
    @DisplayName(
            "V35 assigns destination_id with the same polygon and 3 km buffer as DestinationResolver")
    void polygonBufferMatchesResolver() throws Exception {
        NearbyV2PostgresSupport.recreateEmpty();
        NearbyV2PostgresSupport.migrateTo("34");
        try (Connection connection =
                DriverManager.getConnection(
                        NearbyV2PostgresSupport.jdbcUrl(),
                        NearbyV2PostgresSupport.username(),
                        NearbyV2PostgresSupport.password())) {
            long inside = insert(connection, "Inside", -29.378, -50.875);
            long buffer = insert(connection, "Buffer", -29.573, -50.875);
            long outside = insert(connection, "Outside", -29.600, -50.875);

            NearbyV2PostgresSupport.migrateTo("35");

            Destination destination = destination(connection);
            DestinationResolver resolver =
                    new DestinationResolver(
                            new br.voy.infrastructure.repository.relational
                                    .JacksonGeoJsonPolygonAdapter());
            assertEquals(
                    resolver.resolve(-29.378, -50.875, List.of(destination)) != null,
                    destinationId(connection, inside) != null);
            assertEquals(
                    resolver.resolve(-29.573, -50.875, List.of(destination)) != null,
                    destinationId(connection, buffer) != null);
            assertEquals(
                    resolver.resolve(-29.600, -50.875, List.of(destination)) != null,
                    destinationId(connection, outside) != null);
            assertNotNull(destinationId(connection, inside));
            assertNotNull(destinationId(connection, buffer));
            assertNull(destinationId(connection, outside));
        }
    }

    private static long insert(Connection connection, String name, double lat, double lon)
            throws Exception {
        try (PreparedStatement statement =
                connection.prepareStatement(
                        "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                                + "VALUES (?, 'Rua', ?, ?, 'OSM', 'PUBLISHED') RETURNING id")) {
            statement.setString(1, name);
            statement.setDouble(2, lat);
            statement.setDouble(3, lon);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return rows.getLong(1);
            }
        }
    }

    private static Long destinationId(Connection connection, long placeId) throws Exception {
        try (PreparedStatement statement =
                connection.prepareStatement(
                        "SELECT destination_id FROM registration.place WHERE id = ?")) {
            statement.setLong(1, placeId);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                long value = rows.getLong(1);
                return rows.wasNull() ? null : value;
            }
        }
    }

    private static Destination destination(Connection connection) throws Exception {
        try (PreparedStatement statement =
                connection.prepareStatement(
                        "SELECT id, slug, polygon_geojson, buffer_km FROM registration.destination WHERE slug = 'gramado-canela'")) {
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return Destination.builder()
                        .id(rows.getLong("id"))
                        .slug(rows.getString("slug"))
                        .polygonGeoJson(rows.getString("polygon_geojson"))
                        .bufferKm(rows.getDouble("buffer_km"))
                        .build();
            }
        }
    }
}
