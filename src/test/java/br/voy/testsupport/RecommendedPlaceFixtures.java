package br.voy.testsupport;

import br.voy.domain.entity.Place;
import java.time.LocalDate;

public final class RecommendedPlaceFixtures {

    public static final double PORTO_ALEGRE_LATITUDE = -30.0410;
    public static final double PORTO_ALEGRE_LONGITUDE = -51.2229;
    public static final double GRAMADO_LATITUDE = -29.37855;
    public static final double GRAMADO_LONGITUDE = -50.8744;
    public static final double EARTH_RADIUS_KM = 6371.0;
    public static final double DEFAULT_RADIUS_KM = 10.0;

    private RecommendedPlaceFixtures() {}

    public static Place gramadoSponsored() {
        return sponsored("Fonte do Amor Eterno", GRAMADO_LATITUDE, GRAMADO_LONGITUDE);
    }

    public static Place sponsored(String name, double latitude, double longitude) {
        return Place.builder()
                .id(1L)
                .googlePlaceId("google-" + name)
                .name(name)
                .latitude(latitude)
                .longitude(longitude)
                .status(true)
                .ranking(1)
                .startRecommendation(LocalDate.now().minusDays(1))
                .endRecommendation(LocalDate.now().plusDays(10))
                .build();
    }
}
