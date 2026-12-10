package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.Place;
import br.voy.domain.exception.RecommendedPlacesNotFoundException;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.UserSavedPlaceRepository;
import br.voy.domain.utils.BoundingBox;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class GetRecommendedPlacesDefaultWindowTest {

    private static final double USER_LATITUDE = -29.35995;
    private static final double USER_LONGITUDE = -50.84805;
    private static final String DEFAULT_PLACE_ID = "ChIJsdUuyRc1GZURg7Hy1kfaAeU";

    @Mock private PlaceRepository placeRepository;

    @Mock private UserSavedPlaceRepository userSavedPlaceRepository;

    @Mock private CurrentUserPort currentUserPort;

    @InjectMocks private GetRecommendedPlacesService placeService;

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(placeService, "INITIAL_DEFAULT_BOUNDING_BOX_RADIUS_KM", 10.0);
        ReflectionTestUtils.setField(placeService, "INCREMENTAL_BOUNDING_BOX_RADIUS_KM", 5.0);
        ReflectionTestUtils.setField(placeService, "MAX_PLACE_SIZE_LIST", 5L);
        ReflectionTestUtils.setField(placeService, "LIMIT_MAX_BOUNDING_BOX", 50.0);
        ReflectionTestUtils.setField(placeService, "EARTH_RADIUS_KM", 6371.0);
        ReflectionTestUtils.setField(placeService, "MAX_PAGE_SIZE", 50);
    }

    @Test
    @DisplayName("Should keep an expired default whose window is the one-year seed")
    void shouldKeepExpiredDefaultSeed() {
        LocalDate end = LocalDate.now().minusDays(1);
        Place expiredDefault =
                place(DEFAULT_PLACE_ID, "Fonte do Amor Eterno", true, end.minusYears(1), end);
        Place expiredSponsor =
                place("ChIJ-not-a-default", "Expired Sponsor", true, end.minusYears(1), end);
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(List.of(expiredDefault, expiredSponsor)));

        var response =
                placeService.getRecommendedPlaces(USER_LATITUDE, USER_LONGITUDE, null, 5, null);

        assertEquals(List.of("Fonte do Amor Eterno"), names(response.getPlaces()));
    }

    @Test
    @DisplayName("Should hide an expired sponsor that is not in the default catalog")
    void shouldHideExpiredSponsor() {
        Place expiredSponsor =
                place(
                        "ChIJ-not-a-default",
                        "Expired Sponsor",
                        true,
                        LocalDate.now().minusYears(1),
                        LocalDate.now().minusDays(1));
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(List.of(expiredSponsor)));

        assertThrows(
                RecommendedPlacesNotFoundException.class,
                () ->
                        placeService.getRecommendedPlaces(
                                USER_LATITUDE, USER_LONGITUDE, null, 5, null));
    }

    @Test
    @DisplayName("Should hide an expired default whose custom window was longer than one year")
    void shouldHideLongerCustomWindow() {
        Place custom =
                place(
                        "ChIJSpaceAdvCanelaTest01",
                        "Space Adventure Canela",
                        true,
                        LocalDate.now().minusYears(3),
                        LocalDate.now().minusYears(1));
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(List.of(custom)));

        assertThrows(
                RecommendedPlacesNotFoundException.class,
                () ->
                        placeService.getRecommendedPlaces(
                                USER_LATITUDE, USER_LONGITUDE, null, 5, null));
    }

    @Test
    @DisplayName("Should hide a disabled, future, or open-ended default recommendation")
    void shouldHideDisabledFutureAndOpenEndedDefaults() {
        Place disabled =
                place(
                        DEFAULT_PLACE_ID,
                        "Disabled",
                        false,
                        LocalDate.now().minusYears(1),
                        LocalDate.now().minusDays(1));
        Place future =
                place(
                        "ChIJkT12uPczGZURcExGzF48AoI",
                        "Future",
                        true,
                        LocalDate.now().plusDays(3),
                        LocalDate.now().plusMonths(1));
        Place openEnded =
                place(DEFAULT_PLACE_ID, "Open", true, LocalDate.now().minusMonths(1), null);
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(List.of(disabled)))
                .thenReturn(Optional.of(List.of(future)))
                .thenReturn(Optional.of(List.of(openEnded)));

        assertThrows(
                RecommendedPlacesNotFoundException.class,
                () ->
                        placeService.getRecommendedPlaces(
                                USER_LATITUDE, USER_LONGITUDE, null, 5, null));
        assertThrows(
                RecommendedPlacesNotFoundException.class,
                () ->
                        placeService.getRecommendedPlaces(
                                USER_LATITUDE, USER_LONGITUDE, null, 5, null));
        assertThrows(
                RecommendedPlacesNotFoundException.class,
                () ->
                        placeService.getRecommendedPlaces(
                                USER_LATITUDE, USER_LONGITUDE, null, 5, null));
    }

    @Test
    @DisplayName("Should leave isSaved false and skip the lookup when there is no user")
    void shouldLeaveIsSavedFalseWithoutAUser() {
        LocalDate end = LocalDate.now().plusMonths(1);
        Place active =
                place(DEFAULT_PLACE_ID, "Fonte do Amor Eterno", true, end.minusMonths(1), end);
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(List.of(active)));
        when(currentUserPort.getCurrentUserId()).thenReturn(null);

        var response =
                placeService.getRecommendedPlaces(USER_LATITUDE, USER_LONGITUDE, null, 5, null);

        assertFalse(Boolean.TRUE.equals(response.getPlaces().get(0).getIsSaved()));
        verify(userSavedPlaceRepository, never()).findSavedPlaceIdsByUser(any());
    }

    @Test
    @DisplayName("Should mark isSaved when the current user has saved the place")
    void shouldMarkSavedPlaceForCurrentUser() {
        LocalDate end = LocalDate.now().plusMonths(1);
        Place active =
                place(DEFAULT_PLACE_ID, "Fonte do Amor Eterno", true, end.minusMonths(1), end);
        when(placeRepository.findPlacesWithinBoundingBox(any(BoundingBox.class)))
                .thenReturn(Optional.of(List.of(active)));
        when(currentUserPort.getCurrentUserId()).thenReturn(42L);
        when(userSavedPlaceRepository.findSavedPlaceIdsByUser(42L)).thenReturn(Set.of(700L));

        var response =
                placeService.getRecommendedPlaces(USER_LATITUDE, USER_LONGITUDE, null, 5, null);

        assertTrue(response.getPlaces().get(0).getIsSaved());
    }

    private static List<String> names(List<Place> places) {
        return places.stream().map(Place::getName).toList();
    }

    private static Place place(
            String googlePlaceId,
            String name,
            boolean status,
            LocalDate startRecommendation,
            LocalDate endRecommendation) {
        return Place.builder()
                .id(700L)
                .googlePlaceId(googlePlaceId)
                .name(name)
                .status(status)
                .ranking(1)
                .startRecommendation(startRecommendation)
                .endRecommendation(endRecommendation)
                .latitude(-29.37855)
                .longitude(-50.8744)
                .build();
    }
}
