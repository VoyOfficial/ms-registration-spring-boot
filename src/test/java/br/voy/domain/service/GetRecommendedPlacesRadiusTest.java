package br.voy.domain.service;

import br.voy.domain.entity.Place;
import br.voy.domain.utils.BoundingBox;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@org.junit.jupiter.api.extension.ExtendWith(MockitoExtension.class)
class GetRecommendedPlacesRadiusTest {

    private static final double PORTO_ALEGRE_LATITUDE = -30.0410;
    private static final double PORTO_ALEGRE_LONGITUDE = -51.2229;
    private static final double GRAMADO_LATITUDE = -29.37855;
    private static final double GRAMADO_LONGITUDE = -50.8744;
    private static final double EARTH_RADIUS_KM = 6371.0;
    private static final double DEFAULT_RADIUS_KM = 10.0;

    @Mock private br.voy.domain.repository.PlaceRepository recommendedPlaceRepository;

    @Mock private br.voy.domain.repository.UserSavedPlaceRepository savedPlaceRepository;

    @Mock private br.voy.domain.ports.CurrentUserPort loggedUserPort;

    @InjectMocks private GetRecommendedPlacesService service;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "INITIAL_DEFAULT_BOUNDING_BOX_RADIUS_KM", 10.0);
        ReflectionTestUtils.setField(service, "MAX_PLACE_SIZE_LIST", 5);
        ReflectionTestUtils.setField(service, "LIMIT_MAX_BOUNDING_BOX", 50);
        ReflectionTestUtils.setField(service, "EARTH_RADIUS_KM", EARTH_RADIUS_KM);
        ReflectionTestUtils.setField(service, "MAX_PAGE_SIZE", 50);
    }

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.DisplayName(
            "Must drop a Gramado place when Porto Alegre asks for range 50")
    void haversineDropsPlaceBeyondRequestedRange() {
        // cenary
        stubGramadoSponsored();

        // action
        // validation
        assertPortoAlegreMiss(50.0);
    }

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.DisplayName(
            "Must drop a bounding-box corner that sits beyond the requested range")
    void boundingBoxCornerBeyondRangeIsDropped() {
        // cenary
        double rangeKm = 10.0;
        BoundingBox box =
                br.voy.domain.utils.GeoCalculator.boundingBox(
                        GRAMADO_LATITUDE, GRAMADO_LONGITUDE, rangeKm, EARTH_RADIUS_KM);
        double cornerLatitude = box.getMaxLat();
        double cornerLongitude = box.getMaxLon();
        double cornerDistanceKm =
                br.voy.domain.utils.GeoCalculator.haversineKm(
                        GRAMADO_LATITUDE,
                        GRAMADO_LONGITUDE,
                        cornerLatitude,
                        cornerLongitude,
                        EARTH_RADIUS_KM);
        org.junit.jupiter.api.Assertions.assertTrue(cornerDistanceKm > rangeKm);
        org.junit.jupiter.api.Assertions.assertTrue(
                cornerLatitude >= box.getMinLat() && cornerLatitude <= box.getMaxLat());
        org.junit.jupiter.api.Assertions.assertTrue(
                cornerLongitude >= box.getMinLon() && cornerLongitude <= box.getMaxLon());
        Place corner = sponsored("Corner", cornerLatitude, cornerLongitude);
        List<Place> candidates = new ArrayList<>();
        candidates.add(corner);
        candidates.add(gramadoSponsored());
        Mockito.when(
                        recommendedPlaceRepository.findPlacesWithinBoundingBox(
                                ArgumentMatchers.any(BoundingBox.class)))
                .thenReturn(Optional.of(candidates));

        // action
        List<Place> response =
                service.getRecommendedPlaces(GRAMADO_LATITUDE, GRAMADO_LONGITUDE, rangeKm);

        // validation
        org.junit.jupiter.api.Assertions.assertEquals(1, response.size());
        org.junit.jupiter.api.Assertions.assertEquals(
                "Fonte do Amor Eterno", response.get(0).getName());
        org.junit.jupiter.api.Assertions.assertFalse(
                response.stream().anyMatch(place -> "Corner".equals(place.getName())));
    }

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.DisplayName(
            "Must read candidates once with the default 10 km bounding box")
    void searchUsesSingleBoundingBoxQuery() {
        // cenary
        Mockito.when(
                        recommendedPlaceRepository.findPlacesWithinBoundingBox(
                                ArgumentMatchers.any(BoundingBox.class)))
                .thenReturn(Optional.of(List.of(gramadoSponsored())));
        ArgumentCaptor<BoundingBox> boxCaptor = ArgumentCaptor.forClass(BoundingBox.class);
        BoundingBox expectedBox =
                br.voy.domain.utils.GeoCalculator.boundingBox(
                        GRAMADO_LATITUDE, GRAMADO_LONGITUDE, DEFAULT_RADIUS_KM, EARTH_RADIUS_KM);

        // action
        List<Place> response =
                service.getRecommendedPlaces(GRAMADO_LATITUDE, GRAMADO_LONGITUDE, null);

        // validation
        org.junit.jupiter.api.Assertions.assertFalse(response.isEmpty());
        Mockito.verify(recommendedPlaceRepository, Mockito.times(1))
                .findPlacesWithinBoundingBox(boxCaptor.capture());
        BoundingBox captured = boxCaptor.getValue();
        org.junit.jupiter.api.Assertions.assertEquals(
                expectedBox.getMinLat(), captured.getMinLat(), 1e-9);
        org.junit.jupiter.api.Assertions.assertEquals(
                expectedBox.getMaxLat(), captured.getMaxLat(), 1e-9);
        org.junit.jupiter.api.Assertions.assertEquals(
                expectedBox.getMinLon(), captured.getMinLon(), 1e-9);
        org.junit.jupiter.api.Assertions.assertEquals(
                expectedBox.getMaxLon(), captured.getMaxLon(), 1e-9);
    }

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.DisplayName(
            "Must not return Gramado from Porto Alegre when range is omitted")
    void defaultRangeDoesNotReturnGramadoFromPortoAlegre() {
        // cenary
        stubGramadoSponsored();

        // action
        // validation
        assertPortoAlegreMiss(null);
        Mockito.verify(recommendedPlaceRepository, Mockito.times(1))
                .findPlacesWithinBoundingBox(ArgumentMatchers.any(BoundingBox.class));
    }

    private void stubGramadoSponsored() {
        Mockito.when(
                        recommendedPlaceRepository.findPlacesWithinBoundingBox(
                                ArgumentMatchers.any(BoundingBox.class)))
                .thenReturn(Optional.of(List.of(gramadoSponsored())));
    }

    private void assertPortoAlegreMiss(Double range) {
        org.junit.jupiter.api.Assertions.assertThrows(
                br.voy.domain.exception.RecommendedPlacesNotFoundException.class,
                () ->
                        service.getRecommendedPlaces(
                                PORTO_ALEGRE_LATITUDE, PORTO_ALEGRE_LONGITUDE, range));
    }

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.DisplayName("Don't should accept a range above the configured ceiling")
    void rangeAboveLimitStillReturns400() {
        // cenary
        // action
        br.voy.domain.exception.PlaceSearchRangeExceededException exception =
                org.junit.jupiter.api.Assertions.assertThrows(
                        br.voy.domain.exception.PlaceSearchRangeExceededException.class,
                        () ->
                                service.getRecommendedPlaces(
                                        GRAMADO_LATITUDE, GRAMADO_LONGITUDE, 130.0));

        // validation
        org.junit.jupiter.api.Assertions.assertEquals(50.0, exception.getLimitKm());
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
