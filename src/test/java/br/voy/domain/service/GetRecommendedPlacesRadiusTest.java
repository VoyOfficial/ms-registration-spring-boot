package br.voy.domain.service;

import br.voy.domain.entity.Place;
import br.voy.domain.exception.PlaceSearchRangeExceededException;
import br.voy.domain.exception.RecommendedPlacesNotFoundException;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.UserSavedPlaceRepository;
import br.voy.domain.utils.BoundingBox;
import br.voy.domain.utils.GeoCalculator;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class GetRecommendedPlacesRadiusTest {

    private static final double PORTO_ALEGRE_LATITUDE = -30.0410;
    private static final double PORTO_ALEGRE_LONGITUDE = -51.2229;
    private static final double GRAMADO_LATITUDE = -29.37855;
    private static final double GRAMADO_LONGITUDE = -50.8744;
    private static final double EARTH_RADIUS_KM = 6371.0;

    @Mock private PlaceRepository placeRepository;
    @Mock private UserSavedPlaceRepository userSavedPlaceRepository;
    @Mock private CurrentUserPort currentUserPort;

    @InjectMocks private GetRecommendedPlacesService service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "INITIAL_DEFAULT_BOUNDING_BOX_RADIUS_KM", 10.0);
        ReflectionTestUtils.setField(service, "MAX_PLACE_SIZE_LIST", 5);
        ReflectionTestUtils.setField(service, "LIMIT_MAX_BOUNDING_BOX", 50);
        ReflectionTestUtils.setField(service, "EARTH_RADIUS_KM", EARTH_RADIUS_KM);
        ReflectionTestUtils.setField(service, "MAX_PAGE_SIZE", 50);
    }

    @Test
    void haversineDropsPlaceBeyondRequestedRange() {
        stubGramadoSponsored();
        assertPortoAlegreMiss(50.0);
    }

    @Test
    void boundingBoxCornerBeyondRangeIsDropped() {
        double rangeKm = 10.0;
        BoundingBox box =
                GeoCalculator.boundingBox(
                        GRAMADO_LATITUDE, GRAMADO_LONGITUDE, rangeKm, EARTH_RADIUS_KM);
        double cornerLatitude = box.getMaxLat();
        double cornerLongitude = box.getMaxLon();
        double cornerDistanceKm =
                GeoCalculator.haversineKm(
                        GRAMADO_LATITUDE,
                        GRAMADO_LONGITUDE,
                        cornerLatitude,
                        cornerLongitude,
                        EARTH_RADIUS_KM);
        Assertions.assertTrue(cornerDistanceKm > rangeKm);
        Assertions.assertTrue(
                cornerLatitude >= box.getMinLat() && cornerLatitude <= box.getMaxLat());
        Assertions.assertTrue(
                cornerLongitude >= box.getMinLon() && cornerLongitude <= box.getMaxLon());

        Place corner = sponsored("Corner", cornerLatitude, cornerLongitude);
        Mockito.when(
                        placeRepository.findPlacesWithinBoundingBox(
                                ArgumentMatchers.any(BoundingBox.class)))
                .thenReturn(Optional.of(List.of(corner, gramadoSponsored())));

        List<Place> response =
                service.getRecommendedPlaces(GRAMADO_LATITUDE, GRAMADO_LONGITUDE, rangeKm);

        Assertions.assertEquals(1, response.size());
        Assertions.assertEquals("Fonte do Amor Eterno", response.get(0).getName());
        Assertions.assertFalse(
                response.stream().anyMatch(place -> "Corner".equals(place.getName())));
    }

    @Test
    void searchUsesSingleBoundingBoxQuery() {
        Mockito.when(
                        placeRepository.findPlacesWithinBoundingBox(
                                ArgumentMatchers.any(BoundingBox.class)))
                .thenReturn(Optional.of(List.of(gramadoSponsored())));

        List<Place> response =
                service.getRecommendedPlaces(GRAMADO_LATITUDE, GRAMADO_LONGITUDE, null);

        Assertions.assertFalse(response.isEmpty());
        Mockito.verify(placeRepository, Mockito.times(1))
                .findPlacesWithinBoundingBox(ArgumentMatchers.any(BoundingBox.class));
    }

    @Test
    void defaultRangeDoesNotReturnGramadoFromPortoAlegre() {
        stubGramadoSponsored();
        assertPortoAlegreMiss(null);
        Mockito.verify(placeRepository, Mockito.times(1))
                .findPlacesWithinBoundingBox(ArgumentMatchers.any(BoundingBox.class));
    }

    private void stubGramadoSponsored() {
        Mockito.when(
                        placeRepository.findPlacesWithinBoundingBox(
                                ArgumentMatchers.any(BoundingBox.class)))
                .thenReturn(Optional.of(List.of(gramadoSponsored())));
    }

    private void assertPortoAlegreMiss(Double range) {
        Assertions.assertThrows(
                RecommendedPlacesNotFoundException.class,
                () ->
                        service.getRecommendedPlaces(
                                PORTO_ALEGRE_LATITUDE, PORTO_ALEGRE_LONGITUDE, range));
    }

    @Test
    void rangeAboveLimitStillReturns400() {
        PlaceSearchRangeExceededException exception =
                Assertions.assertThrows(
                        PlaceSearchRangeExceededException.class,
                        () ->
                                service.getRecommendedPlaces(
                                        GRAMADO_LATITUDE, GRAMADO_LONGITUDE, 130.0));

        Assertions.assertEquals(50.0, exception.getLimitKm());
    }

    private static Place gramadoSponsored() {
        return sponsored("Fonte do Amor Eterno", GRAMADO_LATITUDE, GRAMADO_LONGITUDE);
    }

    private static Place sponsored(String name, double latitude, double longitude) {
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
