package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LocalRelevanceComparatorTest {

    private final LocalRelevanceComparator comparator = new LocalRelevanceComparator();

    @Test
    @DisplayName("Locals lead, then own-base, then Google-only, then places under observation")
    void ordersGroups() {
        Place localHigh = place(1L, true, false, false, "0.9", 2d, 0.1, PlaceOrigin.OSM);
        Place localLow = place(2L, true, false, false, "0.4", 0.1, 0.1, PlaceOrigin.OSM);
        Place ownBase = place(3L, false, true, false, "0.95", 0.1, 0.9, PlaceOrigin.OSM);
        Place google = place(4L, false, false, false, null, 0.05, 0.1, PlaceOrigin.GOOGLE);
        Place watching = place(5L, false, false, true, "0.99", 0.1, 0.9, PlaceOrigin.GOOGLE);
        List<Place> places =
                new ArrayList<>(List.of(watching, google, ownBase, localLow, localHigh));
        places.sort(comparator.comparator(place -> distance(place), place -> hotspot(place)));

        assertEquals(List.of(1L, 2L, 3L, 4L, 5L), places.stream().map(Place::getId).toList());
        assertTrue(places.get(4).isInObservation());
    }

    @Test
    @DisplayName("Own-base without score stays ahead of a closer Google-only row")
    void ownBaseBeatsCloserGoogleWithoutScore() {
        Place osm = place(1L, false, true, false, null, 2d, 0.1, PlaceOrigin.OSM);
        Place google = place(2L, false, false, false, null, 0.1, 0.1, PlaceOrigin.GOOGLE);
        List<Place> places = new ArrayList<>(List.of(google, osm));
        places.sort(comparator.comparator(place -> distance(place), place -> hotspot(place)));

        assertEquals(List.of(1L, 2L), places.stream().map(Place::getId).toList());
    }

    @Test
    @DisplayName("A chain ranks after an independent place in the same group")
    void chainRanksAfterIndependent() {
        Place independent = place(1L, false, false, false, null, 1d, 0.1, PlaceOrigin.GOOGLE);
        Place chain =
                place(2L, false, false, false, null, 0.1, 0.1, PlaceOrigin.GOOGLE).toBuilder()
                        .chain(true)
                        .build();
        List<Place> places = new ArrayList<>(List.of(chain, independent));
        places.sort(comparator.comparator(place -> distance(place), place -> hotspot(place)));

        assertEquals(List.of(1L, 2L), places.stream().map(Place::getId).toList());
    }

    @Test
    @DisplayName("Inside observation, a non-chain ranks before a chain")
    void observationChainRanksAfterIndependent() {
        Place independent = place(1L, false, false, true, null, 1d, 0.2, PlaceOrigin.GOOGLE);
        Place chain =
                place(2L, false, false, true, null, 0.1, 0.9, PlaceOrigin.GOOGLE).toBuilder()
                        .chain(true)
                        .build();
        List<Place> places = new ArrayList<>(List.of(chain, independent));
        places.sort(comparator.comparator(place -> distance(place), place -> hotspot(place)));

        assertEquals(List.of(1L, 2L), places.stream().map(Place::getId).toList());
    }

    private static Place place(
            long id,
            boolean local,
            boolean ownBase,
            boolean watching,
            String score,
            double distance,
            double hotspot,
            PlaceOrigin origin) {
        String signals = "{\"hotspot\":" + hotspot + ",\"distance\":" + distance + "}";
        return Place.builder()
                .id(id)
                .local(local)
                .ownBase(ownBase)
                .inObservation(watching)
                .origin(origin)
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
