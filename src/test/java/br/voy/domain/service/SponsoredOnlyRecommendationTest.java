package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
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
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class SponsoredOnlyRecommendationTest {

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
    @DisplayName("With the seed flag off, an organic place never appears in recommendations")
    void organicPlaceIsNotRecommended() {
        Place organic =
                Place.builder()
                        .id(1L)
                        .name("Organic")
                        .local(true)
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .status(false)
                        .build();
        when(placeRepository.findPlacesWithinBoundingBox(any()))
                .thenReturn(Optional.of(List.of(organic)));

        assertThrows(
                RecommendedPlacesNotFoundException.class,
                () -> service.getRecommendedPlaces(-29.37, -50.87, 10d));
    }

    @Test
    @DisplayName("Sponsored rows stay ahead of a Voy seed")
    void sponsoredStayAheadOfSeed() {
        Place sponsor =
                Place.builder()
                        .id(2L)
                        .name("Sponsor")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .status(true)
                        .ranking(1)
                        .endRecommendation(LocalDate.now().plusDays(3))
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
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
        when(placeRepository.findPlacesWithinBoundingBox(any()))
                .thenReturn(Optional.of(List.of(sponsor)));
        when(placeRepository.findByLocalScoreGreaterThanNear(
                        any(),
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of(seed));
        when(destinationRepository.findById(9L))
                .thenReturn(
                        Optional.of(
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

        assertEquals("Sponsor", places.get(0).getName());
        assertEquals("SPONSORED", places.get(0).getRecommendationType());
        assertTrue(
                places.stream()
                        .anyMatch(
                                place -> "VOY_RECOMMENDED".equals(place.getRecommendationType())));
        assertTrue(
                places.stream()
                                .filter(
                                        place ->
                                                "VOY_RECOMMENDED"
                                                        .equals(place.getRecommendationType()))
                                .findFirst()
                                .get()
                                .getId()
                        > 0);
        assertEquals("Seed", places.get(1).getName());
    }

    @Test
    @DisplayName("With the seed flag on, an empty sponsored list is filled before it 404s")
    void seedRunsBeforeTheEmptySponsoredListFails() {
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
        when(placeRepository.findPlacesWithinBoundingBox(any())).thenReturn(Optional.empty());
        when(placeRepository.findByLocalScoreGreaterThanNear(
                        any(),
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of(seed));
        when(destinationRepository.findById(9L))
                .thenReturn(
                        Optional.of(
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
    }
}
