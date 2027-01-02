package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.Place;
import br.voy.domain.exception.InvalidPaginationTokenException;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.UserSavedPlaceRepository;
import br.voy.domain.utils.BoundingBox;
import br.voy.domain.utils.PaginationTokenEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class GetRecommendedPlacesInvalidPageTokenTest {

    @Mock private PlaceRepository placeRepository;

    @Mock private UserSavedPlaceRepository userSavedPlaceRepository;

    @Mock private CurrentUserPort currentUserPort;

    @InjectMocks private GetRecommendedPlacesService placeService;

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(placeService, "INITIAL_DEFAULT_BOUNDING_BOX_RADIUS_KM", 10.0);
        ReflectionTestUtils.setField(placeService, "INCREMENTAL_BOUNDING_BOX_RADIUS_KM", 5.0);
        ReflectionTestUtils.setField(placeService, "MAX_PLACE_SIZE_LIST", 5);
        ReflectionTestUtils.setField(placeService, "LIMIT_MAX_BOUNDING_BOX", 50);
        ReflectionTestUtils.setField(placeService, "EARTH_RADIUS_KM", 6371.0);
        ReflectionTestUtils.setField(placeService, "MAX_PAGE_SIZE", 50);
    }

    @Test
    @DisplayName("Must reject invalid pagination token")
    void invalidTokenDoesNotQueryRepository() {
        String unsigned =
                Base64.getUrlEncoder()
                        .withoutPadding()
                        .encodeToString("100".getBytes(StandardCharsets.UTF_8));
        String signed = PaginationTokenEncoder.encode(3);
        String tampered = signed.substring(0, signed.length() - 2) + "xx";

        assertThrows(
                InvalidPaginationTokenException.class,
                () ->
                        placeService.getRecommendedPlaces(
                                -29.35995, -50.84805, null, 3, "invalid-token"));
        assertThrows(
                InvalidPaginationTokenException.class,
                () -> placeService.getRecommendedPlaces(-29.35995, -50.84805, null, 3, unsigned));
        assertThrows(
                InvalidPaginationTokenException.class,
                () -> placeService.getRecommendedPlaces(-29.35995, -50.84805, null, 3, tampered));
        verify(placeRepository, never()).findPlacesWithinBoundingBox(any(BoundingBox.class));
    }

    @Test
    @DisplayName("Must keep first page when pagination token is blank")
    void blankTokenKeepsFirstPage() {
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(activePlaces()));

        var omitted = placeService.getRecommendedPlaces(-29.35995, -50.84805, null, 3, null);
        var empty = placeService.getRecommendedPlaces(-29.35995, -50.84805, null, 3, "");
        var blank = placeService.getRecommendedPlaces(-29.35995, -50.84805, null, 3, " ");

        assertEquals(3, omitted.getPlaces().size());
        assertEquals(3, empty.getPlaces().size());
        assertEquals(3, blank.getPlaces().size());
    }

    @Test
    @DisplayName("Must paginate with a valid HMAC token")
    void validHmacTokenReturnsSecondPage() {
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(activePlaces()));

        var first = placeService.getRecommendedPlaces(-29.35995, -50.84805, null, 3, null);
        var second =
                placeService.getRecommendedPlaces(
                        -29.35995, -50.84805, null, 3, first.getNextTokenPage());

        assertEquals(3, first.getPlaces().size());
        assertFalse(second.getPlaces().isEmpty());
    }

    private static List<Place> activePlaces() {
        List<Place> places = new ArrayList<>();
        LocalDate start = LocalDate.now().minusDays(1);
        LocalDate end = LocalDate.now().plusYears(1);
        for (int i = 1; i <= 6; i++) {
            places.add(
                    Place.builder()
                            .id((long) i)
                            .googlePlaceId("gp-" + i)
                            .name("Recommended " + i)
                            .status(true)
                            .ranking(i)
                            .startRecommendation(start)
                            .endRecommendation(end)
                            .latitude(-29.37855 + (i * 0.0001))
                            .longitude(-50.8744)
                            .photos(new ArrayList<>())
                            .build());
        }
        return places;
    }
}
