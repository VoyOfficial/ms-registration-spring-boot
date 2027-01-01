package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.Destination;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlacePhoto;
import br.voy.domain.exception.googlePlaces.ListPhotoFetchException;
import br.voy.domain.exception.googlePlaces.PlaceDetailsNotFoundApiClientException;
import br.voy.domain.ports.DestinationQuotaPort;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.repository.PlaceRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ListPhotoFillServiceTest {

    @Mock private GooglePlacesPort googlePlacesPort;
    @Mock private PlaceRepository placeRepository;
    @Mock private DestinationRepository destinationRepository;
    @Mock private DestinationResolver destinationResolver;
    @Mock private DestinationQuotaPort destinationQuotaPort;

    private ListPhotoFillService service;

    @BeforeEach
    void setUp() {
        service =
                new ListPhotoFillService(
                        googlePlacesPort,
                        placeRepository,
                        destinationRepository,
                        destinationResolver,
                        destinationQuotaPort,
                        new DestinationQuotaCalculator(),
                        30);
    }

    @Test
    @DisplayName("A stored banner does not call Google")
    void storedBannerSkipsGoogle() {
        Place place =
                Place.builder()
                        .id(1L)
                        .googlePlaceId("ChIJ-1")
                        .principalPhoto("ref")
                        .photos(
                                List.of(
                                        PlacePhoto.builder()
                                                .photoReference("ref")
                                                .imageBase64("YmFubmVy")
                                                .build()))
                        .build();
        List<Place> filled = service.fill(List.of(place), -29.37, -50.87, 1000);
        assertEquals("YmFubmVy", filled.get(0).principalPhotoBase64());
        verify(googlePlacesPort, never()).fetchListPhoto(any());
        verify(googlePlacesPort, never()).getPlaceDetailsWithoutPhotos(any());
    }

    @Test
    @DisplayName("A place without google_place_id skips Google")
    void placeWithoutGoogleIdSkipsGoogle() {
        Place place = Place.builder().id(2L).name("OSM").build();
        List<Place> filled = service.fill(List.of(place), -29.37, -50.87, 1000);
        assertNull(filled.get(0).principalPhotoBase64());
        verify(googlePlacesPort, never()).fetchListPhoto(any());
        verify(googlePlacesPort, never()).getPlaceDetailsWithoutPhotos(any());
    }

    @Test
    @DisplayName("Details not found does not escape the fill")
    void detailsNotFoundDoesNotEscape() {
        Place place =
                Place.builder().id(3L).googlePlaceId("ChIJ-missing").principalPhoto("").build();
        when(placeRepository.findAllPlacePhotoById(3L)).thenReturn(Optional.empty());
        when(destinationRepository.findAll()).thenReturn(List.of());
        when(destinationResolver.resolve(any(Double.class), any(Double.class), any()))
                .thenReturn(
                        Destination.builder()
                                .id(9L)
                                .dailyGoogleCalls(150)
                                .peakMultiplier(java.math.BigDecimal.valueOf(2.5))
                                .build());
        when(destinationQuotaPort.tryConsume(anyLong(), any(), anyInt())).thenReturn(true);
        when(googlePlacesPort.getPlaceDetailsWithoutPhotos("ChIJ-missing"))
                .thenThrow(new PlaceDetailsNotFoundApiClientException());
        when(placeRepository.savePlace(any())).thenAnswer(invocation -> invocation.getArgument(0));
        assertDoesNotThrow(() -> service.fill(List.of(place), -29.37, -50.87, 1000));
    }

    @Test
    @DisplayName("A swallowed photo failure does not stamp photo_checked_at")
    void photoFetchFailureDoesNotStamp() {
        Place place =
                Place.builder()
                        .id(4L)
                        .googlePlaceId("ChIJ-fail")
                        .principalPhoto("fail-ref")
                        .build();
        when(placeRepository.findAllPlacePhotoById(4L)).thenReturn(Optional.empty());
        when(destinationRepository.findAll()).thenReturn(List.of());
        when(destinationResolver.resolve(any(Double.class), any(Double.class), any()))
                .thenReturn(
                        Destination.builder()
                                .id(9L)
                                .dailyGoogleCalls(150)
                                .peakMultiplier(java.math.BigDecimal.valueOf(2.5))
                                .build());
        when(destinationQuotaPort.tryConsume(anyLong(), any(), anyInt())).thenReturn(true);
        when(googlePlacesPort.fetchListPhoto("fail-ref")).thenThrow(new ListPhotoFetchException());
        List<Place> filled = service.fill(List.of(place), -29.37, -50.87, 1000);
        assertNull(filled.get(0).getPhotoCheckedAt());
        verify(placeRepository, never()).savePlace(any());
    }
}
