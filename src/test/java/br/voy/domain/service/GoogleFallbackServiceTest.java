package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.Coordinates;
import br.voy.domain.entity.Destination;
import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.exception.googlePlaces.OverQueryLimitApiClientException;
import br.voy.domain.exception.googlePlaces.RequestDeniedApiClientException;
import br.voy.domain.ports.DestinationQuotaPort;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.ports.TripadvisorPort;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GoogleFallbackServiceTest {

    @Mock private GooglePlacesPort googlePlacesPort;
    @Mock private TripadvisorPort tripadvisorPort;
    @Mock private DestinationQuotaPort destinationQuotaPort;
    @Mock private PlacePersistService placePersistService;
    private final br.voy.domain.repository.TripadvisorMappingRepository mappingRepository =
            org.mockito.Mockito.mock(br.voy.domain.repository.TripadvisorMappingRepository.class);
    private final br.voy.domain.repository.PlaceRepository placeRepository =
            new br.voy.testsupport.MapPlaceRepository();

    private GoogleFallbackService service;

    @BeforeEach
    void setUp() {
        service =
                new GoogleFallbackService(
                        googlePlacesPort,
                        tripadvisorPort,
                        destinationQuotaPort,
                        placePersistService,
                        mappingRepository,
                        placeRepository,
                        new HardExclusionPolicy(),
                        new DestinationQuotaCalculator(),
                        new ListPhotoFillService(
                                googlePlacesPort,
                                placeRepository,
                                org.mockito.Mockito.mock(
                                        br.voy.domain.repository.DestinationRepository.class),
                                org.mockito.Mockito.mock(DestinationResolver.class),
                                destinationQuotaPort,
                                new DestinationQuotaCalculator(),
                                30),
                        200,
                        30);
        org.mockito.Mockito.lenient()
                .when(mappingRepository.findByPlaceId(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Optional.empty());
    }

    @Test
    @DisplayName("Fallback asks Google first, keeps only the Tripadvisor score, and stores expiry")
    void persistsLastResortWithoutTripadvisorContent() {
        when(destinationQuotaPort.tryConsume(
                        org.mockito.ArgumentMatchers.anyLong(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(true);
        Place google =
                Place.builder()
                        .name("New")
                        .googlePlaceId("ChIJ-new")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any()))
                .thenReturn(new NearbyPlaces(List.of(google), null));
        when(placePersistService.upsertPreservingOrigin(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(
                        invocation ->
                                ((Place) invocation.getArgument(0)).toBuilder().id(9L).build());
        org.mockito.Mockito.when(mappingRepository.findByPlaceId(9L)).thenReturn(Optional.empty());

        List<Place> saved =
                service.supplement(destination(), new Coordinates(-29.37, -50.87), 10000, null);

        assertEquals(1, saved.size());
        assertTrue(saved.get(0).isLastResort());
        assertNull(saved.get(0).getTripadvisorScore());
        verify(tripadvisorPort, never()).scoreOnly(org.mockito.ArgumentMatchers.any());
        ArgumentCaptor<Place> captor = ArgumentCaptor.forClass(Place.class);
        verify(placePersistService).upsertPreservingOrigin(captor.capture());
        assertEquals(PlaceOrigin.GOOGLE, captor.getValue().getOrigin());
        assertNull(captor.getValue().getTripadvisorScore());
        assertTrue(captor.getValue().getExpiresAt().isAfter(LocalDateTime.now().plusDays(29)));
        assertTrue(
                captor.getValue().getGoogleExpiresAt().isAfter(LocalDateTime.now().plusDays(29)));
    }

    @Test
    @DisplayName("A closed Google result is dropped before it is stored")
    void hardExclusionDropsClosedResults() {
        when(destinationQuotaPort.tryConsume(
                        org.mockito.ArgumentMatchers.anyLong(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(true);
        Place closed =
                Place.builder()
                        .name("Closed")
                        .permanentlyClosed(true)
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .build();
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any()))
                .thenReturn(new NearbyPlaces(List.of(closed), null));

        assertTrue(
                service.supplement(destination(), new Coordinates(-29.37, -50.87), 10000, null)
                        .isEmpty());
        verify(placePersistService, never())
                .upsertPreservingOrigin(org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName(
            "Timeout, denial, query limit and a spent quota keep the caller on an empty fallback")
    void failuresDoNotEscape() {
        AtomicInteger calls = new AtomicInteger();
        org.mockito.Mockito.lenient()
                .when(
                        destinationQuotaPort.tryConsume(
                                org.mockito.ArgumentMatchers.anyLong(),
                                org.mockito.ArgumentMatchers.any(),
                                org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(true);
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any()))
                .thenAnswer(
                        invocation -> {
                            int attempt = calls.incrementAndGet();
                            if (attempt == 1) {
                                Thread.sleep(500);
                            }
                            if (attempt == 2) {
                                throw new OverQueryLimitApiClientException();
                            }
                            if (attempt == 3) {
                                throw new RequestDeniedApiClientException();
                            }
                            return new NearbyPlaces(List.of(), null);
                        });

        assertTrue(
                service.supplement(destination(), new Coordinates(0d, 0d), 1000, null).isEmpty());
        assertTrue(
                service.supplement(destination(), new Coordinates(0d, 0d), 1000, null).isEmpty());
        assertTrue(
                service.supplement(destination(), new Coordinates(0d, 0d), 1000, null).isEmpty());

        when(destinationQuotaPort.tryConsume(
                        org.mockito.ArgumentMatchers.anyLong(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(false);
        assertTrue(
                service.supplement(destination(), new Coordinates(0d, 0d), 1000, null).isEmpty());
        verify(googlePlacesPort, org.mockito.Mockito.times(3))
                .getNearbyPlacesWithoutPhotos(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("A quota JDBC failure stays on the local page")
    void quotaFailureDoesNotEscape() {
        when(destinationQuotaPort.tryConsume(
                        org.mockito.ArgumentMatchers.anyLong(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenThrow(new IllegalStateException("quota"));

        assertTrue(
                service.supplement(destination(), new Coordinates(-29.37, -50.87), 10000, null)
                        .isEmpty());
        assertGoogleNeverCalled();
    }

    @Test
    @DisplayName("A destination without quota never calls Google")
    void noQuotaSkipsGoogle() {
        Destination bare =
                Destination.builder().id(1L).coverageVerifiedAt(LocalDateTime.now()).build();

        assertTrue(service.supplement(bare, new Coordinates(0d, 0d), 1000, null).isEmpty());
        assertTrue(service.supplement(null, new Coordinates(0d, 0d), 1000, null).isEmpty());
        assertGoogleNeverCalled();
    }

    @Test
    @DisplayName("A destination without a coverage seal never calls Google")
    void unverifiedCoverageSkipsGoogle() {
        Destination unverified =
                Destination.builder()
                        .id(4L)
                        .dailyGoogleCalls(150)
                        .peakMultiplier(new BigDecimal("2.5"))
                        .build();

        assertTrue(
                service.supplement(unverified, new Coordinates(-29.37, -50.87), 10000, null)
                        .isEmpty());
        assertGoogleNeverCalled();
        verify(destinationQuotaPort, never())
                .tryConsume(
                        org.mockito.ArgumentMatchers.anyLong(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.anyInt());
    }

    private void assertGoogleNeverCalled() {
        verify(googlePlacesPort, never())
                .getNearbyPlacesWithoutPhotos(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("A save failure or a row outside the radius does not escape the fallback")
    void saveFailureAndFarRowsStayOnTheDatabasePage() {
        when(destinationQuotaPort.tryConsume(
                        org.mockito.ArgumentMatchers.anyLong(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(true);
        Place near =
                Place.builder()
                        .name("Near")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
        Place far =
                Place.builder()
                        .name("Far")
                        .latitude(0d)
                        .longitude(0d)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any()))
                .thenReturn(new NearbyPlaces(List.of(far, near), null));
        when(placePersistService.upsertPreservingOrigin(org.mockito.ArgumentMatchers.any()))
                .thenThrow(new IllegalStateException("address"));

        assertTrue(
                service.supplement(destination(), new Coordinates(-29.37, -50.87), 10000, null)
                        .isEmpty());
        ArgumentCaptor<Place> captor = ArgumentCaptor.forClass(Place.class);
        verify(placePersistService).upsertPreservingOrigin(captor.capture());
        assertEquals("Near", captor.getValue().getName());
        assertEquals("", captor.getValue().getAddress());
        assertEquals(4L, captor.getValue().getDestinationId());
    }

    @Test
    @DisplayName("An off-type Google row is not stored")
    void offTypeRowsAreNotPersisted() {
        when(destinationQuotaPort.tryConsume(
                        org.mockito.ArgumentMatchers.anyLong(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(true);
        Place cafe =
                Place.builder()
                        .name("Cafe")
                        .googlePlaceId("ChIJ-cafe")
                        .googleTypes("cafe")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.eq("restaurant"),
                        org.mockito.ArgumentMatchers.any()))
                .thenReturn(new NearbyPlaces(List.of(cafe), null));

        assertTrue(
                service.supplement(
                                destination(), new Coordinates(-29.37, -50.87), 10000, "restaurant")
                        .isEmpty());
        verify(placePersistService, never())
                .upsertPreservingOrigin(org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("An OSM-only type with no Google mapping never calls Google")
    void osmOnlyTypeSkipsGoogle() {
        assertTrue(
                service.supplement(
                                destination(), new Coordinates(-29.37, -50.87), 10000, "viewpoint")
                        .isEmpty());
        assertGoogleNeverCalled();
        verify(destinationQuotaPort, never())
                .tryConsume(
                        org.mockito.ArgumentMatchers.anyLong(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    @DisplayName("The Google fallback pool has eight threads")
    void googleExecutorHasEightThreads() throws Exception {
        Field field = GoogleFallbackService.class.getDeclaredField("googleExecutor");
        field.setAccessible(true);
        ThreadPoolExecutor pool = (ThreadPoolExecutor) field.get(service);
        assertEquals(8, pool.getMaximumPoolSize());
        service.shutdown();
    }

    @Test
    @DisplayName("A slow list photo stays inside the fallback budget")
    void slowPhotoDoesNotExceedFallbackBudget() {
        when(destinationQuotaPort.tryConsume(
                        org.mockito.ArgumentMatchers.anyLong(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(true);
        Place google =
                Place.builder()
                        .name("Photo Budget")
                        .googlePlaceId("ChIJ-photo-budget")
                        .principalPhoto("budget-ref")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any()))
                .thenReturn(new NearbyPlaces(List.of(google), null));
        when(placePersistService.upsertPreservingOrigin(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(
                        invocation ->
                                ((Place) invocation.getArgument(0)).toBuilder().id(11L).build());
        when(googlePlacesPort.fetchListPhoto("budget-ref"))
                .thenAnswer(
                        invocation -> {
                            Thread.sleep(800);
                            return br.voy.domain.entity.PlacePhoto.builder()
                                    .photoReference("budget-ref")
                                    .imageBase64("cGhvdG8=")
                                    .build();
                        });

        long started = System.currentTimeMillis();
        List<Place> saved =
                service.supplement(destination(), new Coordinates(-29.37, -50.87), 10000, null);
        service.attachPhotos(saved, 200);
        long elapsed = System.currentTimeMillis() - started;

        assertEquals(1, saved.size());
        assertTrue(elapsed < 600);
        service.shutdown();
    }

    private static Destination destination() {
        return Destination.builder()
                .id(4L)
                .dailyGoogleCalls(150)
                .peakMultiplier(new BigDecimal("2.5"))
                .coverageVerifiedAt(LocalDateTime.now())
                .build();
    }
}
