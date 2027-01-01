package br.voy.domain.service;

import static br.voy.testsupport.RecommendedPlaceFixtures.DEFAULT_RADIUS_KM;
import static br.voy.testsupport.RecommendedPlaceFixtures.EARTH_RADIUS_KM;
import static br.voy.testsupport.RecommendedPlaceFixtures.GRAMADO_LATITUDE;
import static br.voy.testsupport.RecommendedPlaceFixtures.GRAMADO_LONGITUDE;
import static br.voy.testsupport.RecommendedPlaceFixtures.PORTO_ALEGRE_LATITUDE;
import static br.voy.testsupport.RecommendedPlaceFixtures.PORTO_ALEGRE_LONGITUDE;
import static br.voy.testsupport.RecommendedPlaceFixtures.gramadoSponsored;
import static br.voy.testsupport.RecommendedPlaceFixtures.sponsored;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.Place;
import br.voy.domain.exception.PlaceSearchRangeExceededException;
import br.voy.domain.exception.RecommendedPlacesNotFoundException;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.UserSavedPlaceRepository;
import br.voy.domain.utils.BoundingBox;
import br.voy.domain.utils.GeoCalculator;
import br.voy.testsupport.RecommendedPlacesServiceFixture;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GetRecommendedPlacesRadiusTest {

    @Mock private PlaceRepository placeRepository;

    @Mock private UserSavedPlaceRepository userSavedPlaceRepository;

    @Mock private CurrentUserPort currentUserPort;

    @InjectMocks private GetRecommendedPlacesService service;

    @BeforeEach
    void setUp() {
        RecommendedPlacesServiceFixture.applyDefaultConfig(service);
    }

    @Test
    @DisplayName("Must drop a Gramado place when Porto Alegre asks for range 50")
    void haversineDropsPlaceBeyondRequestedRange() {
        // cenary
        stubGramadoSponsored();

        // action
        RecommendedPlacesNotFoundException exception =
                assertThrows(
                        RecommendedPlacesNotFoundException.class,
                        () ->
                                service.getRecommendedPlaces(
                                        PORTO_ALEGRE_LATITUDE, PORTO_ALEGRE_LONGITUDE, 50.0));

        // validation
        assertEquals(RecommendedPlacesNotFoundException.MESSAGE_KEY, exception.getMessage());
    }

    @Test
    @DisplayName("Must drop a bounding-box corner that sits beyond the requested range")
    void boundingBoxCornerBeyondRangeIsDropped() {
        // cenary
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
        assertTrue(cornerDistanceKm > rangeKm);
        assertTrue(cornerLatitude >= box.getMinLat() && cornerLatitude <= box.getMaxLat());
        assertTrue(cornerLongitude >= box.getMinLon() && cornerLongitude <= box.getMaxLon());
        Place corner = sponsored("Corner", cornerLatitude, cornerLongitude);
        List<Place> candidates = new ArrayList<>();
        candidates.add(corner);
        candidates.add(gramadoSponsored());
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(candidates));

        // action
        List<Place> response =
                service.getRecommendedPlaces(GRAMADO_LATITUDE, GRAMADO_LONGITUDE, rangeKm);

        // validation
        assertEquals(1, response.size());
        assertEquals("Fonte do Amor Eterno", response.get(0).getName());
        assertFalse(response.stream().anyMatch(place -> "Corner".equals(place.getName())));
    }

    @Test
    @DisplayName("Must read candidates once with the default 10 km bounding box")
    void searchUsesSingleBoundingBoxQuery() {
        // cenary
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(List.of(gramadoSponsored())));
        ArgumentCaptor<BoundingBox> boxCaptor = ArgumentCaptor.forClass(BoundingBox.class);
        BoundingBox expectedBox =
                GeoCalculator.boundingBox(
                        GRAMADO_LATITUDE, GRAMADO_LONGITUDE, DEFAULT_RADIUS_KM, EARTH_RADIUS_KM);

        // action
        List<Place> response =
                service.getRecommendedPlaces(GRAMADO_LATITUDE, GRAMADO_LONGITUDE, null);

        // validation
        assertFalse(response.isEmpty());
        verify(placeRepository, times(1)).findPlacesWithinBoundingBox(boxCaptor.capture());
        BoundingBox captured = boxCaptor.getValue();
        assertEquals(expectedBox.getMinLat(), captured.getMinLat(), 1e-9);
        assertEquals(expectedBox.getMaxLat(), captured.getMaxLat(), 1e-9);
        assertEquals(expectedBox.getMinLon(), captured.getMinLon(), 1e-9);
        assertEquals(expectedBox.getMaxLon(), captured.getMaxLon(), 1e-9);
    }

    @Test
    @DisplayName("Must not return Gramado from Porto Alegre when range is omitted")
    void defaultRangeDoesNotReturnGramadoFromPortoAlegre() {
        // cenary
        stubGramadoSponsored();

        // action
        RecommendedPlacesNotFoundException exception =
                assertThrows(
                        RecommendedPlacesNotFoundException.class,
                        () ->
                                service.getRecommendedPlaces(
                                        PORTO_ALEGRE_LATITUDE, PORTO_ALEGRE_LONGITUDE, null));

        // validation
        assertEquals(RecommendedPlacesNotFoundException.MESSAGE_KEY, exception.getMessage());
        verify(placeRepository, times(1)).findPlacesWithinBoundingBox(any(BoundingBox.class));
    }

    @Test
    @DisplayName(
            "Must throw PlaceSearchRangeExceededException when range is above the configured ceiling")
    void rangeAboveLimitStillReturns400() {
        // action
        PlaceSearchRangeExceededException exception =
                assertThrows(
                        PlaceSearchRangeExceededException.class,
                        () ->
                                service.getRecommendedPlaces(
                                        GRAMADO_LATITUDE, GRAMADO_LONGITUDE, 130.0));

        // validation
        assertEquals(50.0, exception.getLimitKm());
    }

    private void stubGramadoSponsored() {
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(List.of(gramadoSponsored())));
    }
}
