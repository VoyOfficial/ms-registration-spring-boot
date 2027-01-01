package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.DedupBand;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.entity.PlaceSourceLink;
import br.voy.domain.entity.PlaceVisibility;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EntityResolutionServiceTest {

    private final EntityResolutionService service = new EntityResolutionService();

    @Test
    @DisplayName("Scores fall into merge, review, or separate bands")
    void decidesByThreshold() {
        assertEquals(DedupBand.AUTO_MERGE, service.decide(0.92));
        assertEquals(DedupBand.AUTO_MERGE, service.decide(0.85));
        assertEquals(DedupBand.PENDING_REVIEW, service.decide(0.84));
        assertEquals(DedupBand.PENDING_REVIEW, service.decide(0.65));
        assertEquals(DedupBand.SEPARATE, service.decide(0.64));
    }

    @Test
    @DisplayName("Automatic merge keeps every source link on the survivor")
    void mergeKeepsLinks() {
        Place osm = Place.builder().id(1L).name("Cafe").origin(PlaceOrigin.OSM).build();
        Place fsq = Place.builder().id(2L).name("Cafe").origin(PlaceOrigin.FSQ_OS).build();
        var merged =
                service.merge(
                        osm,
                        fsq,
                        List.of(
                                PlaceSourceLink.builder()
                                        .placeId(1L)
                                        .source(PlaceSource.OSM)
                                        .externalId("node/1")
                                        .build(),
                                PlaceSourceLink.builder()
                                        .placeId(2L)
                                        .source(PlaceSource.FSQ_OS)
                                        .externalId("fsq-1")
                                        .build()));

        assertEquals(1L, merged.getSurvivor().getId());
        assertEquals(1L, merged.getMerged().getMergedIntoId());
        assertEquals(2, merged.getLinks().size());
        assertTrue(merged.getLinks().stream().allMatch(link -> link.getPlaceId().equals(1L)));
    }

    @Test
    @DisplayName("Merge moves a Google id onto a survivor that has none")
    void mergeMovesGoogleIdOntoSurvivor() {
        Place osm = Place.builder().id(1L).name("Cafe").origin(PlaceOrigin.OSM).build();
        Place google =
                Place.builder()
                        .id(2L)
                        .name("Cafe")
                        .origin(PlaceOrigin.GOOGLE)
                        .googlePlaceId("ChIJ-merge")
                        .build();

        var merged = service.merge(osm, google, List.of());

        assertEquals("ChIJ-merge", merged.getSurvivor().getGooglePlaceId());
        assertNull(merged.getMerged().getGooglePlaceId());
    }

    @Test
    @DisplayName("Merge keeps a Google id already stored on the survivor")
    void mergeKeepsSurvivorGoogleId() {
        Place osm =
                Place.builder()
                        .id(1L)
                        .name("Cafe")
                        .origin(PlaceOrigin.OSM)
                        .googlePlaceId("ChIJ-survivor")
                        .build();
        Place google =
                Place.builder()
                        .id(2L)
                        .name("Cafe")
                        .origin(PlaceOrigin.GOOGLE)
                        .googlePlaceId("ChIJ-absorbed")
                        .build();

        var merged = service.merge(osm, google, List.of());

        assertEquals("ChIJ-survivor", merged.getSurvivor().getGooglePlaceId());
        assertEquals("ChIJ-absorbed", merged.getMerged().getGooglePlaceId());
    }

    @Test
    @DisplayName("Review hides only the incoming place")
    void reviewHidesIncomingOnly() {
        Place published = Place.builder().id(3L).visibility(PlaceVisibility.PUBLISHED).build();
        Place incoming = Place.builder().id(4L).visibility(PlaceVisibility.PUBLISHED).build();

        Place hidden = service.hideIncoming(incoming);

        assertEquals(PlaceVisibility.PENDING_REVIEW, hidden.getVisibility());
        assertEquals(PlaceVisibility.PUBLISHED, published.getVisibility());
        assertNull(published.getMergedIntoId());
    }

    @Test
    @DisplayName("Cross-language names at the same address auto-merge")
    void crossLanguageSameAddressAutoMerges() {
        Place left =
                addressPlace(
                        1L,
                        "fonte local",
                        "Av. Borges de Medeiros, 2659",
                        "tourist_attraction",
                        null);
        Place right =
                addressPlace(
                        2L,
                        "eternal love spring",
                        "Avenida Borges de Medeiros, 2659",
                        "tourist_attraction",
                        null);

        assertTrue(service.score(left, right) >= 0.85d);
        assertEquals(DedupBand.AUTO_MERGE, service.decide(service.score(left, right)));
    }

    @Test
    @DisplayName("Address rule needs a door number and stays inside the distance limits")
    void addressRuleRequiresNumberAndDistance() {
        // cenary
        Place numbered = addressPlace(1L, "fonte local", "Rua das Flores, 100", "cafe", null);
        Place noDoor = addressPlace(2L, "eternal love spring", "Rua das Flores", "cafe", null);
        Place far =
                addressPlace(3L, "eternal love spring", "Rua das Flores, 100", "cafe", null)
                        .toBuilder()
                        .latitude(-29.38)
                        .build();
        Place seed =
                addressPlace(4L, "fonte local", "Av. Borges de Medeiros, 2659", null, null)
                        .toBuilder()
                        .latitude(-29.37855)
                        .longitude(-50.8744)
                        .build();
        Place google =
                addressPlace(
                                5L,
                                "eternal love spring",
                                "Avenida Borges de Medeiros, 2659",
                                null,
                                "establishment,point_of_interest,tourist_attraction")
                        .toBuilder()
                        .latitude(-29.3794017)
                        .longitude(-50.8742479)
                        .build();
        Place genericLeft =
                addressPlace(
                                6L,
                                "fonte local",
                                "Rua das Flores, 100",
                                null,
                                "establishment,point_of_interest")
                        .toBuilder()
                        .latitude(-29.37855)
                        .longitude(-50.8744)
                        .build();
        Place genericRight =
                addressPlace(
                                7L,
                                "eternal love spring",
                                "Rua das Flores, 100",
                                null,
                                "establishment,point_of_interest")
                        .toBuilder()
                        .latitude(-29.3794017)
                        .longitude(-50.8742479)
                        .build();
        Place beyond =
                addressPlace(
                                8L,
                                "eternal love spring",
                                "Avenida Borges de Medeiros, 2659",
                                null,
                                "tourist_attraction")
                        .toBuilder()
                        .latitude(-29.38005)
                        .longitude(-50.8744)
                        .build();
        Place otherDoor =
                addressPlace(
                                9L,
                                "eternal love spring",
                                "Avenida Borges de Medeiros, 2660",
                                null,
                                "tourist_attraction")
                        .toBuilder()
                        .latitude(-29.37882)
                        .longitude(-50.8744)
                        .build();
        Place categoryLeft =
                addressPlace(10L, "fonte local", "Rua das Flores, 100", "cafe", null).toBuilder()
                        .latitude(-29.37855)
                        .longitude(-50.8744)
                        .build();
        Place categoryRight =
                addressPlace(11L, "eternal love spring", "Rua das Flores, 100", "cafe", null)
                        .toBuilder()
                        .latitude(-29.3794017)
                        .longitude(-50.8742479)
                        .build();
        Place otherStreet =
                addressPlace(
                                12L,
                                "eternal love spring",
                                "Rua das Pedras, 100",
                                null,
                                "tourist_attraction")
                        .toBuilder()
                        .latitude(-29.3794017)
                        .longitude(-50.8742479)
                        .build();
        Place shop =
                addressPlace(13L, "fonte local", "Rua das Flores, 100", null, "clothing_store")
                        .toBuilder()
                        .latitude(-29.37855)
                        .longitude(-50.8744)
                        .build();
        Place kitchen =
                addressPlace(14L, "eternal love spring", "Rua das Flores, 100", null, "restaurant")
                        .toBuilder()
                        .latitude(-29.3794017)
                        .longitude(-50.8742479)
                        .build();

        // action
        // validation
        assertTrue(service.score(numbered, noDoor) < 0.85d);
        assertTrue(service.score(numbered, far) < 0.85d);
        assertTrue(service.score(seed, google) >= 0.85d);
        assertTrue(service.score(genericLeft, genericRight) < 0.85d);
        assertTrue(service.score(seed, beyond) < 0.85d);
        assertTrue(service.score(seed, otherDoor) < 0.85d);
        assertTrue(service.score(categoryLeft, categoryRight) < 0.85d);
        assertTrue(service.score(seed, otherStreet) < 0.85d);
        assertTrue(service.score(shop, kitchen) < 0.85d);
    }

    @Test
    @DisplayName("Different categories stay on the name score")
    void incompatibleCategoriesStayOnNameScore() {
        Place left = addressPlace(1L, "fonte local", "Rua das Flores, 100", "lodging", null);
        Place right =
                addressPlace(2L, "eternal love spring", "Rua das Flores, 100", "restaurant", null);

        assertTrue(service.score(left, right) < 0.85d);
        assertEquals(DedupBand.SEPARATE, service.decide(service.score(left, right)));
    }

    @Test
    @DisplayName("Generic Google types alone do not close the address rule")
    void genericGoogleTypesDoNotAddressMerge() {
        Place left =
                addressPlace(
                        1L,
                        "fonte local",
                        "Rua das Flores, 100",
                        null,
                        "establishment,point_of_interest");
        Place right =
                addressPlace(
                        2L,
                        "eternal love spring",
                        "Rua das Flores, 100",
                        null,
                        "establishment,point_of_interest");

        assertTrue(service.score(left, right) < 0.85d);
    }

    @Test
    @DisplayName("A blank category still merges when the other side has a specific type")
    void blankCategoryStillMergesOnAddressWhenOtherHasSpecificType() {
        Place seed = addressPlace(1L, "fonte local", "Rua das Flores, 100", null, null);
        Place google =
                addressPlace(
                        2L,
                        "eternal love spring",
                        "Rua das Flores, 100",
                        null,
                        "establishment,point_of_interest,tourist_attraction");

        assertTrue(service.score(seed, google) >= 0.85d);
    }

    @Test
    @DisplayName("Disjoint specific Google types do not address-merge")
    void disjointGoogleTypesDoNotAddressMerge() {
        Place left = addressPlace(1L, "fonte local", "Rua das Flores, 100", null, "restaurant");
        Place right =
                addressPlace(
                        2L, "eternal love spring", "Rua das Flores, 100", null, "clothing_store");

        assertTrue(service.score(left, right) < 0.85d);
    }

    @Test
    @DisplayName("Both sides without category and specific type do not address-merge")
    void bothBlankCategoryAndTypesDoNotAddressMerge() {
        Place left = addressPlace(1L, "fonte local", "Rua das Flores, 100", null, null);
        Place right = addressPlace(2L, "eternal love spring", "Rua das Flores, 100", null, null);

        assertTrue(service.score(left, right) < 0.85d);
    }

    @Test
    @DisplayName("A blank seed row does not merge with a Google twin that only has generic types")
    void blankSeedDoesNotMergeWithGenericGoogleTypes() {
        Place seed =
                addressPlace(
                        1L,
                        "fonte local",
                        "Av. Borges de Medeiros, 2659 - Centro, Gramado - RS, 95670-000",
                        null,
                        null);
        Place google =
                addressPlace(
                        2L,
                        "eternal love spring",
                        "Avenida Borges de Medeiros, 2659",
                        null,
                        "establishment,point_of_interest");

        assertTrue(service.score(seed, google) < 0.85d);
    }

    private static Place addressPlace(
            long id, String name, String address, String category, String googleTypes) {
        return Place.builder()
                .id(id)
                .name(name)
                .address(address)
                .category(category)
                .googleTypes(googleTypes)
                .latitude(-29.37)
                .longitude(-50.87)
                .visibility(PlaceVisibility.PUBLISHED)
                .build();
    }
}
