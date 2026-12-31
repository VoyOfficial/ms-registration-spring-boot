package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.Place;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class VisitPlacePolicyTest {

    private final VisitPlacePolicy policy = new VisitPlacePolicy();

    @Test
    @DisplayName("Non-visit types and untyped rows leave the default list")
    void excludesNonVisitAndUntyped() {
        assertTrue(policy.isExcluded(place("Hotel", "lodging", null, null)));
        assertTrue(policy.isExcluded(place("Motel", "motel", null, null)));
        assertTrue(policy.isExcluded(place("Apto", "apartment", null, null)));
        assertTrue(policy.isExcluded(place("Cond", "condominium", null, null)));
        assertTrue(policy.isExcluded(place("Banco", "bank", null, null)));
        assertTrue(policy.isExcluded(place("Escola", "school", null, null)));
        assertTrue(policy.isExcluded(place("Forum", "courthouse", null, null)));
        assertTrue(policy.isExcluded(place("Lojas Colombo", "department_store", null, null)));
        assertTrue(policy.isExcluded(place("Sem tipo", null, null, null)));
        assertTrue(policy.isExcluded(place("Hotel Osm", "hotel", null, null)));
        assertFalse(policy.isExcluded(place("Cafe", "cafe", null, null)));
        assertFalse(policy.isExcluded(place("Bar", null, "bar", null)));
        assertFalse(policy.isExcluded(place("Museu", "museum", "museum", null)));
        assertFalse(policy.isExcluded(place("Mirante", "viewpoint", "viewpoint", null)));
        assertFalse(policy.isExcluded(place("Parque", "theme_park", "theme_park", null)));
        assertFalse(policy.isExcluded(place("Misto", "lodging", "restaurant,lodging", null)));
        assertFalse(policy.isExcluded(place("Lanche", "fast_food", null, null)));
        assertFalse(policy.isExcluded(place("Pub", "pub", null, null)));
        assertFalse(policy.isExcluded(place("Galeria", "gallery", null, null)));
        assertFalse(policy.isExcluded(place("Camping", "camp_site", null, null)));
        assertFalse(policy.isExcluded(place("Boate", "nightclub", null, null)));
        assertFalse(
                policy.isExcluded(place("Fsq", "Dining and Drinking > Restaurant", null, null)));
        assertFalse(
                policy.isExcluded(
                        place(
                                "Frango",
                                "Dining and Drinking > Restaurant > Fried Chicken Joint",
                                null,
                                null)));
        assertFalse(
                policy.isExcluded(
                        place(
                                "Italiano",
                                "Dining and Drinking > Restaurant > Italian Restaurant",
                                null,
                                null)));
        assertFalse(
                policy.isExcluded(
                        place(
                                "Cafe Fsq",
                                "Dining and Drinking > Cafe, Coffee, and Tea House > Café",
                                null,
                                null)));
        assertTrue(
                policy.isExcluded(
                        place(
                                "Hotel Fsq",
                                "Travel and Transportation > Lodging > Hotel",
                                null,
                                null)));
        assertFalse(policy.isExcluded(place("Restaurante", "Restaurante", null, null)));
        assertFalse(policy.isExcluded(place("Padaria", "Padaria", null, null)));
        assertFalse(policy.isExcluded(place("Bier", "biergarten", null, null)));
        assertFalse(policy.isExcluded(place("Sorvete", "ice_cream", null, null)));
        assertFalse(policy.isExcluded(place("Praca", "food_court", null, null)));
    }

    @Test
    @DisplayName("City rows leave by type or by name matching place.city")
    void excludesCityWithoutDestinationSeed() {
        assertTrue(
                policy.isExcluded(place("Gramado", "locality", "locality,political", "Gramado")));
        assertTrue(policy.isExcluded(place("São Paulo", null, "cafe", "São Paulo")));
        assertTrue(policy.isExcluded(place("Canela", "city", null, null)));
        assertFalse(policy.isExcluded(place("Cafe Central", "cafe", "cafe", "Gramado")));
    }

    private static Place place(String name, String category, String types, String city) {
        return Place.builder()
                .name(name)
                .category(category)
                .googleTypes(types)
                .city(city)
                .latitude(-29.37)
                .longitude(-50.87)
                .build();
    }
}
