package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.Coordinates;
import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.repository.PlaceRepository;
import br.voy.testsupport.MapLocalScoreSignals;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class GetNearbyPlacesLocalRankingTest {

    private static final double LATITUDE = -28.400;
    private static final double LONGITUDE = -50.100;

    @Mock GooglePlacesPort googlePlacesPort;

    @Mock PlaceRepository placeRepository;

    @Mock PlacePersistService placePersistService;

    @InjectMocks GetNearbyPlacesService service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "pageSize", 20);
        ReflectionTestUtils.setField(service, "earthRadiusKm", 6371.0);
        ReflectionTestUtils.setField(service, "paginationTtlSeconds", 1800L);
        ReflectionTestUtils.setField(
                service, "localRelevanceComparator", new LocalRelevanceComparator());
        ReflectionTestUtils.setField(service, "localScoreSignalsPort", new MapLocalScoreSignals());
        ReflectionTestUtils.setField(service, "hardExclusionPolicy", new HardExclusionPolicy());
    }

    @Test
    @DisplayName("Flag on orders local high, local low, non-local, then observation")
    void flagOnOrdersComparatorGroups() {
        ReflectionTestUtils.setField(service, "nearbyRankingEnabled", true);
        when(placeRepository.findNearbyPlacesByCoordinates(anyDouble(), anyDouble(), anyInt()))
                .thenReturn(
                        List.of(
                                place(1L, "Near Non Local", -28.401, false, false, null, null),
                                place(2L, "Far Local High", -28.420, true, false, "0.900", null),
                                place(3L, "Mid Local Low", -28.410, true, false, "0.200", null),
                                place(
                                        4L,
                                        "Observation",
                                        -28.402,
                                        false,
                                        true,
                                        "0.990",
                                        "{\"hotspot\":0.8}")));
        when(googlePlacesPort.getNearbyPlaces(any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(), null));

        NearbyPlaces page =
                service.getNearbyPlaces(new Coordinates(LATITUDE, LONGITUDE), 5000, "", null);

        assertEquals(
                List.of("Far Local High", "Mid Local Low", "Near Non Local", "Observation"),
                page.getPlaces().stream().map(Place::getName).toList());
        assertEquals(true, page.getPlaces().get(0).isLocal());
        assertEquals(PlaceOrigin.OSM, page.getPlaces().get(0).getOrigin());
    }

    @Test
    @DisplayName("Flag off keeps distance order")
    void flagOffKeepsDistanceOrder() {
        ReflectionTestUtils.setField(service, "nearbyRankingEnabled", false);
        when(placeRepository.findNearbyPlacesByCoordinates(anyDouble(), anyDouble(), anyInt()))
                .thenReturn(
                        List.of(
                                place(2L, "Far Local High", -28.420, true, false, "0.900", null),
                                place(1L, "Near Non Local", -28.401, false, false, null, null)));
        when(googlePlacesPort.getNearbyPlaces(any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(), null));

        NearbyPlaces page =
                service.getNearbyPlaces(new Coordinates(LATITUDE, LONGITUDE), 5000, "", null);

        assertEquals(
                List.of("Near Non Local", "Far Local High"),
                page.getPlaces().stream().map(Place::getName).toList());
    }

    @Test
    @DisplayName("Google fill is reordered by local relevance when the flag is on")
    void googleFillIsReorderedByLocalRelevance() {
        ReflectionTestUtils.setField(service, "nearbyRankingEnabled", true);
        when(placeRepository.findNearbyPlacesByCoordinates(anyDouble(), anyDouble(), anyInt()))
                .thenReturn(List.of());
        Place closerNonLocal =
                place(null, "Google Closer", -28.401, false, false, null, null).toBuilder()
                        .googlePlaceId("g-closer")
                        .build();
        Place fartherLocal =
                place(null, "Google Far Local", -28.420, true, false, "0.950", null).toBuilder()
                        .googlePlaceId("g-local")
                        .build();
        when(googlePlacesPort.getNearbyPlaces(any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(closerNonLocal, fartherLocal), null));

        NearbyPlaces page =
                service.getNearbyPlaces(new Coordinates(LATITUDE, LONGITUDE), 5000, "", null);

        assertEquals(
                List.of("Google Far Local", "Google Closer"),
                page.getPlaces().stream().map(Place::getName).toList());
    }

    private static Place place(
            Long id,
            String name,
            double latitude,
            boolean local,
            boolean observation,
            String score,
            String signals) {
        return Place.builder()
                .id(id)
                .name(name)
                .latitude(latitude)
                .longitude(LONGITUDE)
                .origin(PlaceOrigin.OSM)
                .local(local)
                .inObservation(observation)
                .localScore(score == null ? null : new BigDecimal(score))
                .localScoreSignals(signals)
                .visibility(PlaceVisibility.PUBLISHED)
                .build();
    }
}
