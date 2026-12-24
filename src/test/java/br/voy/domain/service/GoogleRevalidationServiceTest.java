package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.Destination;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceDetails;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.ports.DestinationQuotaPort;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.repository.DestinationRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GoogleRevalidationServiceTest {

    @Mock private GooglePlacesPort googlePlacesPort;
    @Mock private DestinationQuotaPort destinationQuotaPort;
    @Mock private DestinationRepository destinationRepository;
    @Mock private PlacePersistService placePersistService;

    @Test
    @DisplayName("A monthly revalidation updates Google fields and keeps origin")
    void updatesExpiryWithoutDeleting() {
        Place place =
                Place.builder()
                        .id(4L)
                        .destinationId(9L)
                        .origin(PlaceOrigin.OSM)
                        .googlePlaceId("ChIJ-1")
                        .googleExpiresAt(LocalDateTime.now().minusDays(1))
                        .build();
        when(destinationRepository.findById(9L))
                .thenReturn(
                        Optional.of(Destination.builder().id(9L).dailyGoogleCalls(150).build()));
        when(destinationQuotaPort.tryConsume(
                        org.mockito.ArgumentMatchers.anyLong(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(true);
        when(googlePlacesPort.getPlaceDetailsWithoutPhotos("ChIJ-1"))
                .thenReturn(
                        PlaceDetails.builder()
                                .rating(4.1f)
                                .userRatingsTotal(12)
                                .address("Rua")
                                .permanentlyClosed(true)
                                .build());
        when(placePersistService.upsertPreservingOrigin(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        GoogleRevalidationService service = service();

        Place updated = service.revalidate(place);

        assertEquals(PlaceOrigin.OSM, updated.getOrigin());
        assertEquals(4.1f, updated.getRating());
        assertEquals(4L, updated.getId());
        org.junit.jupiter.api.Assertions.assertTrue(updated.isPermanentlyClosed());
    }

    @Test
    @DisplayName("Revalidation reopens a place Google now reports as open")
    void revalidationReopensWhenGoogleReportsOpen() {
        Place place =
                Place.builder()
                        .id(4L)
                        .destinationId(9L)
                        .origin(PlaceOrigin.GOOGLE)
                        .googlePlaceId("ChIJ-1")
                        .permanentlyClosed(true)
                        .build();
        when(destinationRepository.findById(9L))
                .thenReturn(
                        Optional.of(Destination.builder().id(9L).dailyGoogleCalls(150).build()));
        when(destinationQuotaPort.tryConsume(
                        org.mockito.ArgumentMatchers.anyLong(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(true);
        when(googlePlacesPort.getPlaceDetailsWithoutPhotos("ChIJ-1"))
                .thenReturn(PlaceDetails.builder().permanentlyClosed(false).build());
        when(placePersistService.upsertPreservingOrigin(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Place updated = service().revalidate(place);

        org.junit.jupiter.api.Assertions.assertFalse(updated.isPermanentlyClosed());
        verify(placePersistService).upsertPreservingOrigin(org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("Revalidation keeps a closed row when Google omits the status")
    void revalidationKeepsClosedWhenStatusMissing() {
        Place place =
                Place.builder()
                        .id(4L)
                        .destinationId(9L)
                        .origin(PlaceOrigin.GOOGLE)
                        .googlePlaceId("ChIJ-1")
                        .permanentlyClosed(true)
                        .build();
        when(destinationRepository.findById(9L))
                .thenReturn(
                        Optional.of(Destination.builder().id(9L).dailyGoogleCalls(150).build()));
        when(destinationQuotaPort.tryConsume(
                        org.mockito.ArgumentMatchers.anyLong(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(true);
        when(googlePlacesPort.getPlaceDetailsWithoutPhotos("ChIJ-1"))
                .thenReturn(PlaceDetails.builder().rating(4.0f).build());
        when(placePersistService.upsertPreservingOrigin(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Place updated = service().revalidate(place);

        org.junit.jupiter.api.Assertions.assertTrue(updated.isPermanentlyClosed());
        verify(placePersistService).upsertPreservingOrigin(org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("A failed revalidation leaves the row unchanged")
    void failureKeepsTheRow() {
        Place place =
                Place.builder()
                        .id(4L)
                        .destinationId(9L)
                        .origin(PlaceOrigin.GOOGLE)
                        .googlePlaceId("ChIJ-1")
                        .build();
        when(destinationRepository.findById(9L))
                .thenReturn(
                        Optional.of(Destination.builder().id(9L).dailyGoogleCalls(150).build()));
        when(destinationQuotaPort.tryConsume(
                        org.mockito.ArgumentMatchers.anyLong(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(true);
        when(googlePlacesPort.getPlaceDetailsWithoutPhotos("ChIJ-1"))
                .thenThrow(new IllegalStateException("down"));
        GoogleRevalidationService service = service();

        Place kept = service.revalidate(place);

        assertSame(place, kept);
        verify(placePersistService, never())
                .upsertPreservingOrigin(org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("Quota blocks the details call")
    void quotaBlocks() {
        Place place =
                Place.builder()
                        .id(4L)
                        .destinationId(9L)
                        .googlePlaceId("ChIJ-1")
                        .origin(PlaceOrigin.OSM)
                        .build();
        when(destinationRepository.findById(9L))
                .thenReturn(
                        Optional.of(Destination.builder().id(9L).dailyGoogleCalls(150).build()));
        when(destinationQuotaPort.tryConsume(
                        org.mockito.ArgumentMatchers.anyLong(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(false);
        GoogleRevalidationService service = service();

        assertSame(place, service.revalidate(place));
        verify(googlePlacesPort, never())
                .getPlaceDetailsWithoutPhotos(org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("A place without a destination does not call Google")
    void nullDestinationSkipsGoogle() {
        Place place =
                Place.builder().id(4L).origin(PlaceOrigin.GOOGLE).googlePlaceId("ChIJ-1").build();
        GoogleRevalidationService service = service();

        assertSame(place, service.revalidate(place));
        verify(googlePlacesPort, never())
                .getPlaceDetailsWithoutPhotos(org.mockito.ArgumentMatchers.any());
    }

    private GoogleRevalidationService service() {
        return new GoogleRevalidationService(
                googlePlacesPort,
                destinationQuotaPort,
                destinationRepository,
                new DestinationQuotaCalculator(),
                placePersistService,
                30,
                null);
    }
}
