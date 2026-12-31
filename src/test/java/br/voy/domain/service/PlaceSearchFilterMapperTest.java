package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PlaceSearchFilterMapperTest {

    @Test
    @DisplayName("Must map category query tokens to Google types")
    void mustMapCategoryQueryTokens() {
        assertEquals(Set.of("restaurant"), PlaceSearchFilterMapper.queryGoogleTypes("restaurante"));
        assertEquals(
                Set.of("restaurant"), PlaceSearchFilterMapper.queryGoogleTypes("Restaurantes"));
        assertEquals(Set.of("cafe"), PlaceSearchFilterMapper.queryGoogleTypes("café"));
        assertEquals(Set.of("bar"), PlaceSearchFilterMapper.queryGoogleTypes("bar"));
        assertEquals(Set.of("museum"), PlaceSearchFilterMapper.queryGoogleTypes("museu"));
        assertEquals(Set.of("lodging"), PlaceSearchFilterMapper.queryGoogleTypes("hotéis"));
    }

    @Test
    @DisplayName("Must leave a free term without a category type")
    void mustLeaveFreeTermWithoutCategoryType() {
        assertTrue(PlaceSearchFilterMapper.queryGoogleTypes("Pizza").isEmpty());
        assertTrue(PlaceSearchFilterMapper.queryGoogleTypes("Hard Rock").isEmpty());
        assertTrue(PlaceSearchFilterMapper.queryGoogleTypes(" ").isEmpty());
    }
}
