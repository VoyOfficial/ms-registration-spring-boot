package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.Coordinates;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.repository.PlaceRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DiscoverPlacesServiceTest {

    @Mock private PlaceRepository placeRepository;
    @Mock private DestinationRepository destinationRepository;
    @Mock private GoogleFallbackService googleFallbackService;

    private DiscoverPlacesService service;

    @BeforeEach
    void setUp() {
        service =
                new DiscoverPlacesService(
                        placeRepository,
                        destinationRepository,
                        new DestinationResolver(br.voy.testsupport.GeoJsonPolygons::parse),
                        googleFallbackService,
                        new HardExclusionPolicy(),
                        new LocalRelevanceComparator(),
                        new br.voy.testsupport.DiscoverSnapshotStore(),
                        new br.voy.testsupport.MapLocalScoreSignals(),
                        br.voy.testsupport.LocalFirstRankers.create(),
                        10000,
                        20,
                        50d,
                        6371d,
                        1800L,
                        5000L);
        org.mockito.Mockito.lenient()
                .when(googleFallbackService.attachScore(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        org.mockito.Mockito.lenient()
                .when(googleFallbackService.attachScores(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        org.mockito.Mockito.lenient()
                .when(
                        googleFallbackService.attachScores(
                                org.mockito.ArgumentMatchers.any(),
                                org.mockito.ArgumentMatchers.anyLong()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        org.mockito.Mockito.lenient()
                .when(
                        googleFallbackService.attachPhotos(
                                org.mockito.ArgumentMatchers.any(),
                                org.mockito.ArgumentMatchers.anyLong()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        org.mockito.Mockito.lenient()
                .when(placeRepository.findPlacesByIds(org.mockito.ArgumentMatchers.anyList()))
                .thenAnswer(
                        invocation -> {
                            List<Long> ids = invocation.getArgument(0);
                            List<Place> found = new ArrayList<>();
                            List<Place> nearby =
                                    placeRepository.findNearbyPlacesByCoordinates(
                                            -29.37, -50.87, 10000);
                            if (nearby == null) {
                                nearby = List.of();
                            }
                            for (Place place : nearby) {
                                if (place.getId() != null && ids.contains(place.getId())) {
                                    found.add(place);
                                }
                            }
                            Place stale =
                                    Place.builder()
                                            .id(40L)
                                            .name("Stale")
                                            .latitude(-29.37)
                                            .longitude(-50.87)
                                            .origin(PlaceOrigin.GOOGLE)
                                            .visibility(PlaceVisibility.PUBLISHED)
                                            .googleExpiresAt(LocalDateTime.now().minusDays(1))
                                            .category("cafe")
                                            .googleTypes("cafe")
                                            .build();
                            if (ids.contains(40L)) {
                                found.add(stale);
                            }
                            return found;
                        });
    }

    @Test
    @DisplayName("A full local page uses the 10km default and does not call Google")
    void fullPageSkipsGoogle() {
        when(placeRepository.findNearbyPlacesByCoordinates(-29.37, -50.87, 10000))
                .thenReturn(places(25));

        var page = service.discover(new Coordinates(-29.37, -50.87), null, null, null);

        assertEquals(20, page.getPlaces().size());
        assertNotNull(page.getNextTokenPage());
        verify(googleFallbackService, never()).supplement(any(), any(), anyInt(), any());
    }

    @Test
    @DisplayName("A place outside the real radius is dropped")
    void distanceIsAHardFilter() {
        Place far =
                Place.builder()
                        .id(1L)
                        .name("Far")
                        .latitude(-29.27)
                        .longitude(-50.87)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .category("cafe")
                        .googleTypes("cafe")
                        .build();
        when(placeRepository.findNearbyPlacesByCoordinates(anyDouble(), anyDouble(), anyInt()))
                .thenReturn(List.of(far));
        when(destinationRepository.findAll()).thenReturn(List.of());
        when(googleFallbackService.supplement(any(), any(), anyInt(), any())).thenReturn(List.of());

        var page = service.discover(new Coordinates(-29.37, -50.87), 10000, null, null);

        assertTrue(page.getPlaces().isEmpty());
    }

    @Test
    @DisplayName("An expired Google row is still served and marked stale")
    void expiredGoogleRowStays() {
        Place stale =
                Place.builder()
                        .id(40L)
                        .name("Stale")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .origin(PlaceOrigin.GOOGLE)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .googleExpiresAt(LocalDateTime.now().minusDays(1))
                        .category("cafe")
                        .googleTypes("cafe")
                        .build();
        when(placeRepository.findNearbyPlacesByCoordinates(anyDouble(), anyDouble(), anyInt()))
                .thenReturn(places(19));
        when(destinationRepository.findAll()).thenReturn(List.of());
        Place duplicate =
                Place.builder()
                        .id(1L)
                        .name("Already listed")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .category("cafe")
                        .googleTypes("cafe")
                        .build();
        when(googleFallbackService.supplement(any(), any(), anyInt(), any()))
                .thenReturn(List.of(duplicate, stale));

        var page = service.discover(new Coordinates(-29.37, -50.87), 10000, null, null);

        assertTrue(
                page.getPlaces().stream()
                        .anyMatch(place -> place.getId().equals(40L) && place.isGoogleStale()));
        assertEquals(
                (long) page.getPlaces().size(),
                page.getPlaces().stream().map(Place::getId).distinct().count());
        assertEquals(
                1L, page.getPlaces().stream().filter(place -> place.getId().equals(1L)).count());
        assertFalse(page.getPlaces().isEmpty());
    }

    @Test
    @DisplayName("No configured destination means the fallback is asked with a null destination")
    void missingDestinationDoesNotInventQuota() {
        when(placeRepository.findNearbyPlacesByCoordinates(anyDouble(), anyDouble(), anyInt()))
                .thenReturn(List.of());
        when(destinationRepository.findAll()).thenReturn(List.of());
        when(googleFallbackService.supplement(any(), any(), anyInt(), any())).thenReturn(List.of());

        var page = service.discover(new Coordinates(0d, 0d), 10000, null, null);

        assertNull(page.getNextTokenPage());
        verify(googleFallbackService)
                .supplement(org.mockito.ArgumentMatchers.isNull(), any(), anyInt(), any());
    }

    @Test
    @DisplayName("A nextPageToken returns the following discover page")
    void nextPageTokenReturnsSecondPage() {
        List<Place> all = places(25);
        when(placeRepository.findNearbyPlacesByCoordinates(-29.37, -50.87, 10000)).thenReturn(all);
        when(placeRepository.findPlacesByIds(org.mockito.ArgumentMatchers.<List<Long>>any()))
                .thenAnswer(
                        invocation -> {
                            List<?> ids = invocation.getArgument(0);
                            List<Place> found = new ArrayList<>();
                            for (Place place : all) {
                                if (ids.contains(place.getId())) {
                                    found.add(place);
                                }
                            }
                            return found;
                        });

        var first = service.discover(new Coordinates(-29.37, -50.87), null, null, null);
        var second =
                service.discover(
                        new Coordinates(-29.37, -50.87), null, null, first.getNextTokenPage());

        assertEquals(20, first.getPlaces().size());
        assertEquals(5, second.getPlaces().size());
        assertNull(second.getNextTokenPage());
    }

    @Test
    @DisplayName("Observation order reads hotspot from JSON even with spaces")
    void hotspotJsonWithSpacesSortsObservation() {
        Place low =
                Place.builder()
                        .id(1L)
                        .name("Low")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .inObservation(true)
                        .localScoreSignals("{\"hotspot\": 0.10}")
                        .category("tourist_attraction")
                        .googleTypes("tourist_attraction")
                        .build();
        Place high =
                Place.builder()
                        .id(2L)
                        .name("High")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .inObservation(true)
                        .localScoreSignals("{\"hotspot\": 0.90}")
                        .category("tourist_attraction")
                        .googleTypes("tourist_attraction")
                        .build();
        when(placeRepository.findNearbyPlacesByCoordinates(anyDouble(), anyDouble(), anyInt()))
                .thenReturn(List.of(low, high));
        when(destinationRepository.findAll()).thenReturn(List.of());
        when(googleFallbackService.supplement(any(), any(), anyInt(), any())).thenReturn(List.of());

        var page = service.discover(new Coordinates(-29.37, -50.87), 10000, null, null);

        assertEquals("High", page.getPlaces().get(0).getName());
        assertEquals("Low", page.getPlaces().get(1).getName());
    }

    @Test
    @DisplayName(
            "Discover ranks OSM ahead of closer Google, demotes a chain, and drops hotel and city")
    void ranksOwnBaseDemotesChainAndDropsNonVisit() {
        Place osm =
                Place.builder()
                        .id(1L)
                        .name("Osm Far Cafe")
                        .latitude(-29.40)
                        .longitude(-50.90)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .origin(PlaceOrigin.OSM)
                        .category("cafe")
                        .googleTypes("cafe")
                        .build();
        Place google =
                Place.builder()
                        .id(2L)
                        .name("Google Near Cafe")
                        .latitude(-29.371)
                        .longitude(-50.871)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .origin(PlaceOrigin.GOOGLE)
                        .category("cafe")
                        .googleTypes("cafe")
                        .build();
        Place chain =
                Place.builder()
                        .id(3L)
                        .name("McDonald's")
                        .latitude(-29.372)
                        .longitude(-50.872)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .origin(PlaceOrigin.GOOGLE)
                        .category("restaurant")
                        .googleTypes("restaurant")
                        .build();
        Place hotel =
                Place.builder()
                        .id(4L)
                        .name("Hotel Centro")
                        .latitude(-29.371)
                        .longitude(-50.871)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .origin(PlaceOrigin.GOOGLE)
                        .category("lodging")
                        .googleTypes("lodging")
                        .city("Gramado")
                        .build();
        Place city =
                Place.builder()
                        .id(5L)
                        .name("Gramado")
                        .latitude(-29.371)
                        .longitude(-50.871)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .origin(PlaceOrigin.GOOGLE)
                        .category("locality")
                        .googleTypes("locality")
                        .city("Gramado")
                        .build();
        when(placeRepository.findNearbyPlacesByCoordinates(anyDouble(), anyDouble(), anyInt()))
                .thenReturn(List.of(google, chain, hotel, city, osm));
        when(destinationRepository.findAll()).thenReturn(List.of());
        when(googleFallbackService.supplement(any(), any(), anyInt(), any())).thenReturn(List.of());

        var page = service.discover(new Coordinates(-29.37, -50.87), 10000, null, null);

        assertEquals(
                List.of("Osm Far Cafe", "Google Near Cafe", "McDonald's"),
                page.getPlaces().stream().map(Place::getName).toList());
    }

    private static List<Place> places(int count) {
        List<Place> places = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            places.add(
                    Place.builder()
                            .id((long) index + 1)
                            .name("Place " + index)
                            .latitude(-29.37)
                            .longitude(-50.87)
                            .visibility(PlaceVisibility.PUBLISHED)
                            .origin(PlaceOrigin.OSM)
                            .category("cafe")
                            .googleTypes("cafe")
                            .build());
        }
        return places;
    }
}
