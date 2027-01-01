package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.TouristHotspot;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LocalPlaceSignalsTest {

    private final LocalScoreCalculator calculator = new LocalScoreCalculator();
    private final LocalPlaceSignals signals = new LocalPlaceSignals(calculator);

    @Test
    @DisplayName("Google-only rows keep persistable signals at zero even with a hotspot")
    void googleOnlyHasNoPersistableSignals() {
        Place google =
                Place.builder()
                        .name("Cafe Google")
                        .origin(PlaceOrigin.GOOGLE)
                        .category("cafe")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .build();
        TouristHotspot hotspot =
                TouristHotspot.builder()
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .radiusMeters(800)
                        .build();

        var result = calculator.calculate(signals.signals(google, List.of(hotspot), false));

        assertFalse(result.isPresent());
        assertTrue(result.getSignalsJson().contains("\"hidden\":0"));
        assertTrue(result.getSignalsJson().contains("\"value\":0"));
        assertTrue(result.getSignalsJson().contains("\"hotspot\":0"));
    }

    @Test
    @DisplayName("Own-base rows keep hidden and value unless the name or flag is a chain")
    void ownBaseSignalsFollowChain() {
        Place osm =
                Place.builder().name("Cafe Local").origin(PlaceOrigin.OSM).category("cafe").build();
        Place chain =
                Place.builder()
                        .name("McDonald's")
                        .origin(PlaceOrigin.OSM)
                        .category("restaurant")
                        .build();
        Place flagged =
                Place.builder()
                        .name("Cafe Flagged")
                        .origin(PlaceOrigin.OSM)
                        .category("cafe")
                        .chain(true)
                        .build();

        var osmResult = calculator.calculate(signals.signals(osm, List.of(), true));
        var chainResult = calculator.calculate(signals.signals(chain, List.of(), true));
        var flaggedResult = calculator.calculate(signals.signals(flagged, List.of(), true));

        assertTrue(osmResult.getSignalsJson().contains("\"hidden\":1"));
        assertTrue(osmResult.getSignalsJson().contains("\"value\":1"));
        assertTrue(chainResult.getSignalsJson().contains("\"hidden\":0"));
        assertTrue(chainResult.getSignalsJson().contains("\"value\":0"));
        assertTrue(flaggedResult.getSignalsJson().contains("\"hidden\":0"));
        assertTrue(flaggedResult.getSignalsJson().contains("\"value\":0"));
    }

    @Test
    @DisplayName("A non-local attraction is under observation without hotspot rows")
    void attractionIsObservationWithoutHotspots() {
        Place attraction =
                Place.builder()
                        .name("Fonte")
                        .origin(PlaceOrigin.GOOGLE)
                        .category("tourist_attraction")
                        .googleTypes("tourist_attraction")
                        .build();

        assertTrue(signals.inObservation(attraction, List.of()));
        assertFalse(signals.inObservation(attraction.toBuilder().local(true).build(), List.of()));
        assertTrue(
                signals.inObservation(
                        attraction.toBuilder().category("museum").googleTypes("museum").build(),
                        List.of()));
        assertTrue(
                signals.inObservation(
                        attraction.toBuilder()
                                .category("viewpoint")
                                .googleTypes("viewpoint")
                                .build(),
                        List.of()));
        assertTrue(
                signals.inObservation(
                        attraction.toBuilder()
                                .category("theme_park")
                                .googleTypes("theme_park")
                                .build(),
                        List.of()));
    }
}
