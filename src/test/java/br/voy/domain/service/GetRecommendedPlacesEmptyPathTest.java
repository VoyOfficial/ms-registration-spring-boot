package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.Destination;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.exception.RecommendedPlacesNotFoundException;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.UserSavedPlaceRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class GetRecommendedPlacesEmptyPathTest {

    @Mock private PlaceRepository placeRepository;
    @Mock private UserSavedPlaceRepository userSavedPlaceRepository;
    @Mock private CurrentUserPort currentUserPort;
    @Mock private DestinationRepository destinationRepository;

    private GetRecommendedPlacesService service;

    @BeforeEach
    void setUp() {
        service = new GetRecommendedPlacesService();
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
    }

    @Test
    @DisplayName("Empty ceiling probe reads once and does not expand from 10 km to 50 km")
    void emptyPathReadsOnceAtExpansionCeiling() {
        when(placeRepository.findActiveRecommendedPlacesWithinBoundingBox(any(), any()))
                .thenReturn(List.of());

        assertThrows(
                RecommendedPlacesNotFoundException.class,
                () -> service.getRecommendedPlaces(-23.5614, -46.6559, null));

        verify(placeRepository, times(1))
                .findActiveRecommendedPlacesWithinBoundingBox(any(), any());
    }

    @Test
    @DisplayName("Ceiling probe applies hard exclusion before deciding the path is empty")
    void emptyProbeAppliesHardExclusion() {
        Place hidden =
                Place.builder()
                        .id(1L)
                        .name("Hidden")
                        .latitude(-23.5614)
                        .longitude(-46.6559)
                        .visibility(PlaceVisibility.PENDING_REVIEW)
                        .status(true)
                        .endRecommendation(LocalDate.now().plusDays(1))
                        .build();
        when(placeRepository.findActiveRecommendedPlacesWithinBoundingBox(any(), any()))
                .thenReturn(List.of(hidden));

        assertThrows(
                RecommendedPlacesNotFoundException.class,
                () -> service.getRecommendedPlaces(-23.5614, -46.6559, null));

        verify(placeRepository, times(1))
                .findActiveRecommendedPlacesWithinBoundingBox(any(), any());
    }

    @Test
    @DisplayName("Ceiling probe applies haversine so a box corner beyond the radius stays empty")
    void emptyProbeAppliesHaversine() {
        Place far =
                Place.builder()
                        .id(2L)
                        .name("Corner")
                        .latitude(-23.5614)
                        .longitude(-46.6559 + 0.7)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .status(true)
                        .endRecommendation(LocalDate.now().plusDays(1))
                        .build();
        when(placeRepository.findActiveRecommendedPlacesWithinBoundingBox(any(), any()))
                .thenReturn(List.of(far));

        assertThrows(
                RecommendedPlacesNotFoundException.class,
                () -> service.getRecommendedPlaces(-23.5614, -46.6559, null));
    }

    @Test
    @DisplayName("Seed still runs when the ceiling probe finds no sponsored place")
    void seedRunsWhenCeilingProbeIsEmpty() {
        when(placeRepository.findActiveRecommendedPlacesWithinBoundingBox(any(), any()))
                .thenReturn(List.of());
        Place seed =
                Place.builder()
                        .id(3L)
                        .name("Seed")
                        .local(true)
                        .destinationId(9L)
                        .latitude(-29.3701)
                        .longitude(-50.87)
                        .localScore(new BigDecimal("0.91"))
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
        when(placeRepository.findByLocalScoreGreaterThanNear(
                        any(),
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of(seed));
        when(destinationRepository.findAll())
                .thenReturn(
                        List.of(
                                Destination.builder()
                                        .id(9L)
                                        .coverageVerifiedAt(LocalDateTime.now())
                                        .build()));
        ReflectionTestUtils.setField(
                service,
                "recommendationSeedPolicy",
                new RecommendationSeedPolicy(
                        placeRepository,
                        destinationRepository,
                        new HardExclusionPolicy(),
                        true,
                        "0.8",
                        5));

        List<Place> places = service.getRecommendedPlaces(-29.37, -50.87, 10d);

        assertEquals(1, places.size());
        assertEquals("VOY_RECOMMENDED", places.get(0).getRecommendationType());
        verify(placeRepository, times(1))
                .findActiveRecommendedPlacesWithinBoundingBox(any(), any());
    }
}
