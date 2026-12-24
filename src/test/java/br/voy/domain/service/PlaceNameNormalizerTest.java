package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PlaceNameNormalizerTest {

    @Test
    @DisplayName("Distinct non-Latin names do not match")
    void distinctNonLatinNamesStaySeparate() {
        assertFalse(PlaceNameNormalizer.sameName("東京", "大阪"));
    }

    @Test
    @DisplayName("Identical non-Latin names match after case and accent fold")
    void identicalNonLatinNamesMatch() {
        assertTrue(PlaceNameNormalizer.sameName("東京", "東京"));
        assertTrue(PlaceNameNormalizer.sameName("Café", "cafe"));
    }

    @Test
    @DisplayName("Names that stay empty after the fold do not match")
    void emptyFoldDoesNotMatch() {
        assertFalse(PlaceNameNormalizer.sameName("!!!", "???"));
        assertFalse(PlaceNameNormalizer.sameName("", ""));
    }
}
