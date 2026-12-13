package br.voy.infrastructure.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.PlaceVisibility;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PlaceModelTest {

    @Test
    @DisplayName("Maps provenance, local flag and score between the row and the domain")
    void mapsV2Columns() {
        LocalDateTime synced = LocalDateTime.of(2026, 1, 1, 0, 0);
        Place place =
                Place.builder()
                        .id(7L)
                        .name("Cafe")
                        .googlePlaceId("ChIJ-abc")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .origin(PlaceOrigin.OSM)
                        .local(true)
                        .inObservation(false)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .category("cafe")
                        .googleSyncedAt(synced)
                        .googleExpiresAt(synced.plusDays(30))
                        .localScore(new BigDecimal("0.800"))
                        .localScoreSignals("{\"curator\":1}")
                        .build();

        Place mapped = new PlaceModel(place).toDomain();

        assertEquals(PlaceOrigin.OSM, mapped.getOrigin());
        assertTrue(mapped.isLocal());
        assertEquals(PlaceVisibility.PUBLISHED, mapped.getVisibility());
        assertEquals("cafe", mapped.getCategory());
        assertEquals(synced.plusDays(30), mapped.getGoogleExpiresAt());
        assertEquals(new BigDecimal("0.800"), mapped.getLocalScore());
        assertEquals("ChIJ-abc", mapped.getGooglePlaceId());
    }
}
