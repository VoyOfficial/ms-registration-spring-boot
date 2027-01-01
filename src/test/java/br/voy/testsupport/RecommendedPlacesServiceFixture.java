package br.voy.testsupport;

import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.UserSavedPlaceRepository;
import br.voy.domain.service.GetRecommendedPlacesService;
import br.voy.domain.service.HardExclusionPolicy;
import org.springframework.test.util.ReflectionTestUtils;

public final class RecommendedPlacesServiceFixture {

    private RecommendedPlacesServiceFixture() {}

    public static GetRecommendedPlacesService service(
            PlaceRepository placeRepository,
            UserSavedPlaceRepository userSavedPlaceRepository,
            CurrentUserPort currentUserPort) {
        GetRecommendedPlacesService service = new GetRecommendedPlacesService();
        ReflectionTestUtils.setField(service, "placeRepository", placeRepository);
        ReflectionTestUtils.setField(service, "userSavedPlaceRepository", userSavedPlaceRepository);
        ReflectionTestUtils.setField(service, "currentUserPort", currentUserPort);
        ReflectionTestUtils.setField(service, "INITIAL_DEFAULT_BOUNDING_BOX_RADIUS_KM", 10.0);
        ReflectionTestUtils.setField(service, "INCREMENTAL_BOUNDING_BOX_RADIUS_KM", 5.0);
        ReflectionTestUtils.setField(service, "MAX_PLACE_SIZE_LIST", 5L);
        ReflectionTestUtils.setField(service, "LIMIT_MAX_BOUNDING_BOX", 50.0);
        ReflectionTestUtils.setField(service, "EARTH_RADIUS_KM", 6371.0);
        ReflectionTestUtils.setField(service, "MAX_PAGE_SIZE", 50);
        ReflectionTestUtils.setField(service, "hardExclusionPolicy", new HardExclusionPolicy());
        return service;
    }
}
