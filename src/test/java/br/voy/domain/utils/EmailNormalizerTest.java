package br.voy.domain.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EmailNormalizerTest {

    @Test
    @DisplayName("Email is trimmed and lowercased")
    void emailIsTrimmedAndLowercased() {
        assertEquals("ada@voy.test", EmailNormalizer.normalize("  Ada@Voy.TEST "));
        assertEquals("", EmailNormalizer.normalize(null));
    }
}
