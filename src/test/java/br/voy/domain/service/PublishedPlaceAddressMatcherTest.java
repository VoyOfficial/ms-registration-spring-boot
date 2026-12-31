package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.testsupport.MapPlaceRepository;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PublishedPlaceAddressMatcherTest {

    @Test
    @DisplayName("Matches a published Google row at the same address")
    void matchesPublishedGoogleRow() {
        MapPlaceRepository store = new MapPlaceRepository();
        store.savePlace(
                published(4L, "fonte local", PlaceOrigin.GOOGLE, PlaceVisibility.PUBLISHED, null));
        PublishedPlaceAddressMatcher matcher = new PublishedPlaceAddressMatcher(store);

        Optional<Place> matched =
                matcher.match(incoming("eternal love spring", PlaceOrigin.GOOGLE));

        assertEquals(4L, matched.orElseThrow().getId());
    }

    @Test
    @DisplayName("Ignores absorbed and pending-review rows")
    void ignoresAbsorbedAndPendingReview() {
        MapPlaceRepository store = new MapPlaceRepository();
        store.savePlace(
                published(5L, "fonte local", PlaceOrigin.GOOGLE, PlaceVisibility.PUBLISHED, 8L));
        store.savePlace(
                published(
                        6L, "fonte local", PlaceOrigin.OSM, PlaceVisibility.PENDING_REVIEW, null));
        PublishedPlaceAddressMatcher matcher = new PublishedPlaceAddressMatcher(store);

        assertTrue(matcher.match(incoming("eternal love spring", PlaceOrigin.GOOGLE)).isEmpty());
    }

    @Test
    @DisplayName("Tie on distance keeps the smaller id")
    void tieKeepsSmallerId() {
        MapPlaceRepository store = new MapPlaceRepository();
        store.savePlace(
                published(9L, "fonte local", PlaceOrigin.OSM, PlaceVisibility.PUBLISHED, null));
        store.savePlace(
                published(3L, "fonte local", PlaceOrigin.OSM, PlaceVisibility.PUBLISHED, null));
        PublishedPlaceAddressMatcher matcher = new PublishedPlaceAddressMatcher(store);

        assertEquals(
                3L,
                matcher.match(incoming("eternal love spring", PlaceOrigin.GOOGLE))
                        .orElseThrow()
                        .getId());
    }

    private static Place published(
            long id,
            String name,
            PlaceOrigin origin,
            PlaceVisibility visibility,
            Long mergedIntoId) {
        return Place.builder()
                .id(id)
                .name(name)
                .address("Rua das Flores, 100")
                .category("tourist_attraction")
                .origin(origin)
                .visibility(visibility)
                .mergedIntoId(mergedIntoId)
                .latitude(-29.37)
                .longitude(-50.87)
                .build();
    }

    private static Place incoming(String name, PlaceOrigin origin) {
        return Place.builder()
                .name(name)
                .address("Rua das Flores, 100")
                .category("tourist_attraction")
                .origin(origin)
                .visibility(PlaceVisibility.PUBLISHED)
                .latitude(-29.37)
                .longitude(-50.87)
                .build();
    }
}
