package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import br.voy.domain.entity.Destination;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DestinationResolverTest {

    private static final String SQUARE =
            "{\"type\":\"Polygon\",\"coordinates\":[[[-50.0,-29.0],[-49.0,-29.0],[-49.0,-28.0],[-50.0,-28.0],[-50.0,-29.0]]]}";

    private final DestinationResolver resolver =
            new DestinationResolver(br.voy.testsupport.GeoJsonPolygons::parse);

    @Test
    @DisplayName("A user inside the 3km buffer belongs to the destination and one past it does not")
    void bufferIsThreeKilometers() {
        Destination destination =
                Destination.builder()
                        .id(1L)
                        .slug("launch")
                        .polygonGeoJson(SQUARE)
                        .bufferKm(3d)
                        .build();

        assertEquals(destination, resolver.resolve(-27.97754, -49.5, List.of(destination)));
        assertNull(resolver.resolve(-27.96856, -49.5, List.of(destination)));
    }
}
