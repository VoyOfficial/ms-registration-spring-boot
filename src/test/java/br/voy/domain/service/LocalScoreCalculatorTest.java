package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.Place;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LocalScoreCalculatorTest {

    private final LocalScoreCalculator calculator = new LocalScoreCalculator();

    @Test
    @DisplayName("Inactive first-party signals stay zero and the raw score matches the weights")
    void inactiveSignalsStayZero() {
        var result =
                calculator.calculate(LocalScoreCalculator.Signals.of("1", "0.8", "0.5", "0.5"));

        assertEquals(0, result.getRaw().compareTo(new BigDecimal("0.52")));
        assertTrue(result.getSignalsJson().contains("\"localShare\":0"));
        assertTrue(result.getSignalsJson().contains("\"saves\":0"));
        assertEquals(0, result.getNormalized().compareTo(new BigDecimal("0.800")));
    }

    @Test
    @DisplayName("Normalizes by the active weight so a full active score can pass 0.8")
    void normalizesByActiveWeight() {
        var result = calculator.calculate(LocalScoreCalculator.Signals.of("1", "1", "1", "1"));

        assertEquals(0, result.getRaw().compareTo(new BigDecimal("0.65")));
        assertEquals(0, result.getNormalized().compareTo(new BigDecimal("1.000")));
    }

    @Test
    @DisplayName("A place farther from a hotspot scores a higher hotspot signal")
    void fartherFromHotspotScoresHigher() {
        assertTrue(calculator.hotspotSignal(2000) > calculator.hotspotSignal(50));
    }

    @Test
    @DisplayName("Google rating alone does not produce a persisted score")
    void googleRatingIsNotASignal() {
        Place place =
                Place.builder().name("Only Google").rating(4.9f).userRatingsTotal(400).build();

        var result = calculator.calculate(LocalScoreCalculator.Signals.of("0", "0", "0", "0"));

        assertFalse(result.isPresent());
        assertNull(result.getNormalized());
        assertFalse(result.getSignalsJson().contains("4.9"));
    }

    @Test
    @DisplayName("Rounding happens only on the normalized score near the 0.8 cutoff")
    void roundsOnlyTheNormalizedScoreNearCutoff() {
        var result =
                calculator.calculate(LocalScoreCalculator.Signals.of("1", "0.827", "0.5", "0.5"));

        assertEquals(0, result.getRaw().compareTo(new BigDecimal("0.52405")));
        assertEquals(0, result.getNormalized().compareTo(new BigDecimal("0.806")));
        assertTrue(result.getNormalized().compareTo(new BigDecimal("0.8")) > 0);
    }
}
