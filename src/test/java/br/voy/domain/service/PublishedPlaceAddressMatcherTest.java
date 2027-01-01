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

    @Test
    @DisplayName("Matches a specific-type twin at 96 m when the seed has no type")
    void matchesSpecificTypeTwinAtNinetySixMeters() {
        // cenary
        MapPlaceRepository store = new MapPlaceRepository();
        store.savePlace(seedAtIssueDistance(21L, null, null));
        PublishedPlaceAddressMatcher matcher = new PublishedPlaceAddressMatcher(store);

        // action
        Optional<Place> matched =
                matcher.match(googleTwinAtIssueDistance("establishment,tourist_attraction"));

        // validation
        assertEquals(21L, matched.orElseThrow().getId());
    }

    @Test
    @DisplayName("Category-only rows at 96 m do not match")
    void categoryOnlyAtNinetySixMetersDoesNotMatch() {
        // cenary
        MapPlaceRepository store = new MapPlaceRepository();
        store.savePlace(seedAtIssueDistance(22L, "cafe", null));
        PublishedPlaceAddressMatcher matcher = new PublishedPlaceAddressMatcher(store);
        Place incoming =
                googleTwinAtIssueDistance(null).toBuilder()
                        .category("cafe")
                        .googleTypes(null)
                        .build();

        // action
        Optional<Place> matched = matcher.match(incoming);

        // validation
        assertTrue(matched.isEmpty());
    }

    @Test
    @DisplayName("Different streets at 96 m do not match")
    void differentStreetsAtNinetySixMetersDoNotMatch() {
        // cenary
        MapPlaceRepository store = new MapPlaceRepository();
        store.savePlace(
                seedAtIssueDistance(23L, null, "tourist_attraction").toBuilder()
                        .address("Rua Distancia Alfa, 190")
                        .build());
        PublishedPlaceAddressMatcher matcher = new PublishedPlaceAddressMatcher(store);
        Place incoming =
                googleTwinAtIssueDistance("tourist_attraction").toBuilder()
                        .address("Rua Distancia Beta, 190")
                        .build();

        // action
        Optional<Place> matched = matcher.match(incoming);

        // validation
        assertTrue(matched.isEmpty());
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

    private static Place seedAtIssueDistance(long id, String category, String googleTypes) {
        return Place.builder()
                .id(id)
                .name("fonte local")
                .address("Av. Borges de Medeiros, 2659")
                .category(category)
                .googleTypes(googleTypes)
                .origin(PlaceOrigin.GOOGLE)
                .visibility(PlaceVisibility.PUBLISHED)
                .latitude(-29.37855)
                .longitude(-50.8744)
                .build();
    }

    private static Place googleTwinAtIssueDistance(String googleTypes) {
        return Place.builder()
                .name("eternal love spring")
                .address("Avenida Borges de Medeiros, 2659")
                .googleTypes(googleTypes)
                .origin(PlaceOrigin.GOOGLE)
                .visibility(PlaceVisibility.PUBLISHED)
                .latitude(-29.3794017)
                .longitude(-50.8742479)
                .build();
    }
}
