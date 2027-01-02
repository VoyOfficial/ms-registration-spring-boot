package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SearchDuplicateCollapserTest {

    private final SearchDuplicateCollapser collapser = new SearchDuplicateCollapser();

    @Test
    @DisplayName("Must collapse the same normalized name within fifty meters to the highest volume")
    void mustCollapseSameNormalizedNameWithinFiftyMetersToHighestVolume() {
        Place low =
                place(
                        1L,
                        "gp-low",
                        "Café da banca",
                        5.0f,
                        2,
                        -29.37460,
                        -50.87640,
                        PlaceOrigin.GOOGLE);
        Place high =
                place(
                        2L,
                        "gp-high",
                        "Café da Banca",
                        4.5f,
                        1316,
                        -29.37464,
                        -50.87640,
                        PlaceOrigin.GOOGLE);

        SearchDuplicateCollapser.Collapse collapse = collapser.collapse(List.of(low, high), 50);

        assertEquals(1, collapse.survivors().size());
        assertEquals("gp-high", collapse.survivors().get(0).getGooglePlaceId());
        assertEquals(
                Set.of("gp-low", "gp-high", "local-1", "local-2"), collapse.memberShownIds(high));
    }

    @Test
    @DisplayName("Must keep same name beyond fifty meters and different names nearby")
    void keepsSameNameBeyondFiftyMetersAndDifferentNamesNearby() {
        Place first =
                place(1L, "gp1", "Cafe Norte", 4.0f, 20, -29.37460, -50.87640, PlaceOrigin.GOOGLE);
        Place far =
                place(2L, "gp2", "Cafe Norte", 4.2f, 30, -29.37510, -50.87640, PlaceOrigin.GOOGLE);
        Place other =
                place(3L, "gp3", "Cafe Sul", 4.8f, 40, -29.37461, -50.87640, PlaceOrigin.GOOGLE);

        SearchDuplicateCollapser.Collapse collapse =
                collapser.collapse(List.of(first, far, other), 50);

        assertEquals(
                Set.of("gp1", "gp2", "gp3"),
                collapse.survivors().stream()
                        .map(Place::getGooglePlaceId)
                        .collect(Collectors.toSet()));
    }

    @Test
    @DisplayName("Must not chain A-B-C beyond the survivor radius")
    void doesNotChainBeyondSurvivorRadius() {
        Place survivor =
                place(
                        1L,
                        "gp-a",
                        "Cafe Chain",
                        4.5f,
                        100,
                        -29.37460,
                        -50.87640,
                        PlaceOrigin.GOOGLE);
        Place middle =
                place(2L, "gp-b", "Cafe Chain", 4.4f, 50, -29.37496, -50.87640, PlaceOrigin.GOOGLE);
        Place far =
                place(3L, "gp-c", "Cafe Chain", 4.3f, 10, -29.37532, -50.87640, PlaceOrigin.GOOGLE);

        SearchDuplicateCollapser.Collapse collapse =
                collapser.collapse(List.of(survivor, middle, far), 50);

        Set<String> ids =
                collapse.survivors().stream()
                        .map(Place::getGooglePlaceId)
                        .collect(Collectors.toSet());
        assertTrue(ids.contains("gp-a"));
        assertTrue(ids.contains("gp-c"));
        assertEquals(2, ids.size());
    }

    @Test
    @DisplayName("Must break a volume tie with rating then lower id")
    void mustBreakVolumeTieWithRatingThenLowerId() {
        Place higherRating =
                place(
                        9L,
                        "gp-rating",
                        "Cafe Tie",
                        4.8f,
                        40,
                        -29.37460,
                        -50.87640,
                        PlaceOrigin.GOOGLE);
        Place lowerRating =
                place(3L, "gp-id", "Cafe Tie", 4.1f, 40, -29.37461, -50.87640, PlaceOrigin.GOOGLE);

        SearchDuplicateCollapser.Collapse ratingTie =
                collapser.collapse(List.of(lowerRating, higherRating), 50);

        assertEquals(1, ratingTie.survivors().size());
        assertEquals("gp-rating", ratingTie.survivors().get(0).getGooglePlaceId());

        Place lowerId =
                place(
                        3L,
                        "gp-low-id",
                        "Cafe Tie",
                        4.8f,
                        40,
                        -29.37460,
                        -50.87640,
                        PlaceOrigin.GOOGLE);
        Place higherId =
                place(
                        9L,
                        "gp-high-id",
                        "Cafe Tie",
                        4.8f,
                        40,
                        -29.37461,
                        -50.87640,
                        PlaceOrigin.GOOGLE);
        Place nullId =
                place(
                        null,
                        "gp-null",
                        "Cafe Tie",
                        4.8f,
                        40,
                        -29.37462,
                        -50.87640,
                        PlaceOrigin.GOOGLE);

        SearchDuplicateCollapser.Collapse idTie =
                collapser.collapse(List.of(higherId, nullId, lowerId), 50);

        assertEquals(1, idTie.survivors().size());
        assertEquals("gp-low-id", idTie.survivors().get(0).getGooglePlaceId());
    }

    private static Place place(
            Long id,
            String googlePlaceId,
            String name,
            Float rating,
            Integer userRatingsTotal,
            double latitude,
            double longitude,
            PlaceOrigin origin) {
        return Place.builder()
                .id(id)
                .googlePlaceId(googlePlaceId)
                .name(name)
                .rating(rating)
                .userRatingsTotal(userRatingsTotal)
                .latitude(latitude)
                .longitude(longitude)
                .origin(origin)
                .build();
    }
}
