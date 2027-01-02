package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.Place;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SearchRatingConfidenceTest {

    @Test
    @DisplayName("Must treat nine ratings as ineligible and ten as eligible")
    void mustTreatNineRatingsAsIneligibleAndTenAsEligible() {
        assertFalse(SearchRatingConfidence.eligible(place(4.9f, 9), 10));
        assertTrue(SearchRatingConfidence.eligible(place(4.9f, 10), 10));
    }

    @Test
    @DisplayName("Must treat null rating or null volume as ineligible")
    void mustTreatNullRatingOrNullVolumeAsIneligible() {
        assertFalse(SearchRatingConfidence.eligible(place(null, 20), 10));
        assertFalse(SearchRatingConfidence.eligible(place(4.5f, null), 10));
        assertFalse(SearchRatingConfidence.eligible(null, 10));
    }

    private static Place place(Float rating, Integer userRatingsTotal) {
        return Place.builder().rating(rating).userRatingsTotal(userRatingsTotal).build();
    }
}
