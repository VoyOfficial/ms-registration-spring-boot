package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceVisibility;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class HardExclusionPolicyTest {

    private final HardExclusionPolicy policy = new HardExclusionPolicy();

    @Test
    @DisplayName("Pending, merged, closed and invalid coordinates are excluded")
    void excludesHardRules() {
        assertTrue(
                policy.isExcluded(
                        Place.builder()
                                .visibility(PlaceVisibility.PENDING_REVIEW)
                                .latitude(1)
                                .longitude(1)
                                .build()));
        assertTrue(
                policy.isExcluded(
                        Place.builder().mergedIntoId(9L).latitude(1).longitude(1).build()));
        assertTrue(
                policy.isExcluded(
                        Place.builder().permanentlyClosed(true).latitude(1).longitude(1).build()));
        assertTrue(policy.isExcluded(Place.builder().latitude(120).longitude(10).build()));
        assertTrue(policy.isExcluded(Place.builder().latitude(0).longitude(0).build()));
        assertFalse(
                policy.isExcluded(
                        Place.builder()
                                .visibility(PlaceVisibility.PUBLISHED)
                                .latitude(-29.37)
                                .longitude(-50.87)
                                .build()));
    }
}
