package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.Coordinates;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.exception.RecommendedPlacesNotFoundException;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.UserSavedPlaceRepository;
import java.time.LocalDate;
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
class HardExclusionListsTest {

    @Mock private PlaceRepository placeRepository;
    @Mock private GooglePlacesPort googlePlacesPort;
    @Mock private PlacePersistService placePersistService;
    @Mock private UserSavedPlaceRepository userSavedPlaceRepository;
    @Mock private CurrentUserPort currentUserPort;
    @Mock private DestinationRepository destinationRepository;
    @Mock private GoogleFallbackService googleFallbackService;
    @Mock private ListPhotoFillService listPhotoFillService;

    @InjectMocks private GetNearbyPlacesService nearby;
    @InjectMocks private GetRecommendedPlacesService recommended;

    @BeforeEach
    void setUp() {
        HardExclusionPolicy policy = new HardExclusionPolicy();
        ReflectionTestUtils.setField(nearby, "pageSize", 20);
        ReflectionTestUtils.setField(nearby, "hardExclusionPolicy", policy);
        ReflectionTestUtils.setField(recommended, "INITIAL_DEFAULT_BOUNDING_BOX_RADIUS_KM", 10.0);
        ReflectionTestUtils.setField(recommended, "INCREMENTAL_BOUNDING_BOX_RADIUS_KM", 5.0);
        ReflectionTestUtils.setField(recommended, "MAX_PLACE_SIZE_LIST", 5);
        ReflectionTestUtils.setField(recommended, "LIMIT_MAX_BOUNDING_BOX", 50.0);
        ReflectionTestUtils.setField(recommended, "EARTH_RADIUS_KM", 6371.0);
        ReflectionTestUtils.setField(recommended, "MAX_PAGE_SIZE", 50);
        ReflectionTestUtils.setField(recommended, "hardExclusionPolicy", policy);
    }

    @Test
    @DisplayName("Pending review is hidden from nearby, discover and recommendations")
    void pendingReviewIsHiddenFromEveryList() {
        Place hidden =
                Place.builder()
                        .id(1L)
                        .googlePlaceId("hidden")
                        .name("Hidden")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .visibility(PlaceVisibility.PENDING_REVIEW)
                        .status(true)
                        .endRecommendation(LocalDate.now().plusDays(1))
                        .googleTypes("cafe")
                        .build();
        Place visible =
                hidden.toBuilder()
                        .id(2L)
                        .googlePlaceId("visible")
                        .name("Visible")
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
        DiscoverPlacesService discover = discover();
        when(destinationRepository.findAll()).thenReturn(List.of());
        when(googleFallbackService.supplement(any(), any(), anyInt(), any())).thenReturn(List.of());
        when(placeRepository.findNearbyPlacesByCoordinates(anyDouble(), anyDouble(), anyInt()))
                .thenReturn(List.of(hidden, visible));
        org.mockito.Mockito.lenient()
                .when(placeRepository.findPlacesByIds(org.mockito.ArgumentMatchers.anyList()))
                .thenReturn(List.of(hidden, visible));
        org.mockito.Mockito.lenient()
                .when(googleFallbackService.attachScore(any()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        org.mockito.Mockito.lenient()
                .when(
                        listPhotoFillService.fill(
                                org.mockito.ArgumentMatchers.any(),
                                org.mockito.ArgumentMatchers.any(),
                                org.mockito.ArgumentMatchers.any(),
                                org.mockito.ArgumentMatchers.anyLong()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        org.mockito.Mockito.lenient()
                .when(googleFallbackService.attachScores(org.mockito.ArgumentMatchers.anyList()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(placeRepository.findPlacesWithinBoundingBox(any()))
                .thenReturn(Optional.of(List.of(hidden, visible)));
        when(googlePlacesPort.getNearbyPlaces(any(), any(), any(), any()))
                .thenReturn(new br.voy.domain.entity.NearbyPlaces(List.of(), null));

        assertEquals(
                1,
                nearby.getNearbyPlaces(new Coordinates(-29.37, -50.87), 10000, "", null)
                        .getPlaces()
                        .size());
        assertEquals(
                "Visible",
                discover.discover(new Coordinates(-29.37, -50.87), 10000, "", null)
                        .getPlaces()
                        .get(0)
                        .getName());
        assertEquals(1, recommended.getRecommendedPlaces(-29.37, -50.87, 10d).size());
        assertTrue(
                discover
                        .discover(new Coordinates(-29.37, -50.87), 10000, "", null)
                        .getPlaces()
                        .stream()
                        .noneMatch(
                                place -> place.getVisibility() == PlaceVisibility.PENDING_REVIEW));
    }

    @Test
    @DisplayName("A list made only of excluded places does not surface them")
    void excludedOnlyRecommendationsAreEmpty() {
        Place hidden =
                Place.builder()
                        .id(1L)
                        .name("Hidden")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .visibility(PlaceVisibility.PENDING_REVIEW)
                        .status(true)
                        .endRecommendation(LocalDate.now().plusDays(1))
                        .build();
        when(placeRepository.findPlacesWithinBoundingBox(any()))
                .thenReturn(Optional.of(List.of(hidden)));

        assertThrows(
                RecommendedPlacesNotFoundException.class,
                () -> recommended.getRecommendedPlaces(-29.37, -50.87, 10d));
    }

    private DiscoverPlacesService discover() {
        return new DiscoverPlacesService(
                placeRepository,
                destinationRepository,
                new DestinationResolver(br.voy.testsupport.GeoJsonPolygons::parse),
                googleFallbackService,
                listPhotoFillService,
                new HardExclusionPolicy(),
                new LocalRelevanceComparator(),
                new br.voy.testsupport.DiscoverSnapshotStore(),
                new br.voy.testsupport.MapLocalScoreSignals(),
                10000,
                20,
                50d,
                6371d,
                1800L,
                5000L);
    }
}
