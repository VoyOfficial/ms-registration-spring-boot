package br.voy.domain.service;

import br.voy.domain.entity.Place;
import java.util.ArrayList;
import java.util.List;

final class SearchPlacesServiceTestSupport {

    private SearchPlacesServiceTestSupport() {}

    static List<Place> cafeRows(
            String idPrefix,
            String namePrefix,
            int count,
            float rating,
            int total,
            double latitude) {
        List<Place> places = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            places.add(
                    place(
                            idPrefix + index,
                            namePrefix + index,
                            "cafe",
                            rating,
                            total,
                            latitude,
                            -50.87720));
        }
        return places;
    }

    static Place localPlace(Long id, String name, double latitude) {
        return Place.builder()
                .id(id)
                .name(name)
                .googleTypes("cafe")
                .rating(4.0f)
                .userRatingsTotal(20)
                .address(name + " address")
                .city("Gramado")
                .latitude(latitude)
                .longitude(-50.87720)
                .photos(new ArrayList<>())
                .build();
    }

    static Place place(
            String googlePlaceId,
            String name,
            String googleTypes,
            Float rating,
            Integer userRatingsTotal,
            double latitude,
            double longitude) {
        return Place.builder()
                .googlePlaceId(googlePlaceId)
                .name(name)
                .googleTypes(googleTypes)
                .rating(rating)
                .userRatingsTotal(userRatingsTotal)
                .address(name + " address")
                .city("Gramado")
                .latitude(latitude)
                .longitude(longitude)
                .photos(new ArrayList<>())
                .build();
    }
}
