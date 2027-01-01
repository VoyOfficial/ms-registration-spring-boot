package br.voy.testsupport;

import br.voy.domain.service.GetRecommendedPlacesService;
import org.springframework.test.util.ReflectionTestUtils;

public final class RecommendedPlacesServiceFixture {

    private RecommendedPlacesServiceFixture() {}

    public static void applyDefaultConfig(GetRecommendedPlacesService service) {
        ReflectionTestUtils.setField(service, "INITIAL_DEFAULT_BOUNDING_BOX_RADIUS_KM", 10.0);
        ReflectionTestUtils.setField(service, "MAX_PLACE_SIZE_LIST", 5L);
        ReflectionTestUtils.setField(service, "LIMIT_MAX_BOUNDING_BOX", 50.0);
        ReflectionTestUtils.setField(service, "EARTH_RADIUS_KM", 6371.0);
        ReflectionTestUtils.setField(service, "MAX_PAGE_SIZE", 50);
    }
}
