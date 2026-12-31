package br.voy.domain.service;

import br.voy.domain.entity.Place;

public final class SearchRatingConfidence {

    private SearchRatingConfidence() {}

    public static boolean eligible(Place place, int minRatings) {
        return place != null
                && place.getRating() != null
                && place.getUserRatingsTotal() != null
                && place.getUserRatingsTotal() >= minRatings;
    }
}
