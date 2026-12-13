package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.Place;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LocalRelevanceComparatorTest {

    private final LocalRelevanceComparator comparator = new LocalRelevanceComparator();

    @Test
    @DisplayName("Locals lead, then everyone else, then places under observation")
    void ordersGroups() {
        Place localHigh = place(1L, true, false, "0.9", 2d, 0.1);
        Place localLow = place(2L, true, false, "0.4", 0.1, 0.1);
        Place other = place(3L, false, false, "0.95", 0.1, 0.9);
        Place unscored = place(4L, false, false, null, 0.2, 0.1);
        Place watching = place(5L, false, true, "0.99", 0.1, 0.9);
        List<Place> places =
                new ArrayList<>(List.of(watching, unscored, other, localLow, localHigh));
        places.sort(comparator.comparator(place -> distance(place), place -> hotspot(place)));

        assertEquals(List.of(1L, 2L, 3L, 4L, 5L), places.stream().map(Place::getId).toList());
        assertTrue(places.get(4).isInObservation());
    }

    private static Place place(
            long id,
            boolean local,
            boolean watching,
            String score,
            double distance,
            double hotspot) {
        String signals = "{\"hotspot\":" + hotspot + ",\"distance\":" + distance + "}";
        return Place.builder()
                .id(id)
                .local(local)
                .inObservation(watching)
                .localScore(score == null ? null : new BigDecimal(score))
                .localScoreSignals(signals)
                .latitude(distance)
                .longitude(0)
                .build();
    }

    private static double distance(Place place) {
        return place.getLatitude();
    }

    private static double hotspot(Place place) {
        String signals = place.getLocalScoreSignals();
        int start = signals.indexOf("\"hotspot\":") + "\"hotspot\":".length();
        int end = signals.indexOf(',', start);
        return Double.parseDouble(signals.substring(start, end));
    }
}
