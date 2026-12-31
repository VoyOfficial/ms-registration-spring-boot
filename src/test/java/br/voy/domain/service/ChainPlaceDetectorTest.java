package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChainPlaceDetectorTest {

    private final ChainPlaceDetector detector = new ChainPlaceDetector();

    @Test
    @DisplayName("Chain tokens match normalized names and skip unrelated words")
    void matchesChainNames() {
        assertTrue(detector.isChain("Méqui 1000"));
        assertTrue(detector.isChain("McDonald's"));
        assertTrue(detector.isChain("Domino's"));
        assertTrue(detector.isChain("Bob's"));
        assertTrue(detector.isChain("Bob's Burgers"));
        assertTrue(detector.isChain("Hard Rock Cafe"));
        assertTrue(detector.isChain("BK Centro"));
        assertFalse(detector.isChain("Café Colonial"));
        assertFalse(detector.isChain("Bank"));
        assertFalse(detector.isChain("Bank of Brazil"));
        assertFalse(detector.isChain("bobsled"));
    }
}
