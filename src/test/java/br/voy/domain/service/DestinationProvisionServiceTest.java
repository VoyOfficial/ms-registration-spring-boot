package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.Destination;
import br.voy.domain.entity.MunicipalBoundary;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.ports.OsmAdminBoundaryPort;
import br.voy.domain.repository.DestinationRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DestinationProvisionServiceTest {

    @Mock private DestinationRepository destinationRepository;
    @Mock private OsmAdminBoundaryPort boundaryPort;
    @Mock private CurrentUserPort currentUserPort;

    @Test
    @DisplayName("Existing destination is reused")
    void existingDestinationIsReused() {
        // cenary
        Destination gramado =
                Destination.builder()
                        .id(1L)
                        .slug("gramado-canela")
                        .polygonGeoJson(
                                "{\"type\":\"Polygon\",\"coordinates\":[[[-51.05,-29.55],[-50.70,-29.55],[-50.70,-29.20],[-51.05,-29.20],[-51.05,-29.55]]]}")
                        .bufferKm(3d)
                        .build();
        when(destinationRepository.findAll()).thenReturn(List.of(gramado));
        DestinationProvisionService service = service();

        // action
        Destination found = service.ensure(-29.3746, -50.8764);

        // validation
        assertEquals("gramado-canela", found.getSlug());
        verify(boundaryPort, never()).findMunicipality(-29.3746, -50.8764);
    }

    @Test
    @DisplayName("Unknown coordinate creates municipality with default quota")
    void unknownCoordinateCreatesMunicipality() {
        // cenary
        when(currentUserPort.getCurrentUserId()).thenReturn(9L);
        when(destinationRepository.findAll()).thenReturn(List.of());
        when(destinationRepository.findBySlug("osm-99")).thenReturn(Optional.empty());
        when(boundaryPort.findMunicipality(-23.5614, -46.6559))
                .thenReturn(
                        Optional.of(
                                MunicipalBoundary.builder()
                                        .relationId("99")
                                        .name("Sao Paulo")
                                        .centroidLatitude(-23.5614)
                                        .centroidLongitude(-46.6559)
                                        .polygonGeoJson(
                                                "{\"type\":\"Polygon\",\"coordinates\":[[[-46.7,-23.6],[-46.6,-23.6],[-46.6,-23.5],[-46.7,-23.5],[-46.7,-23.6]]]}")
                                        .build()));
        when(destinationRepository.save(any()))
                .thenAnswer(
                        invocation -> {
                            Destination draft = invocation.getArgument(0);
                            return draft.toBuilder().id(7L).build();
                        });
        DestinationProvisionService service = service();

        // action
        Destination created = service.ensure(-23.5614, -46.6559);

        // validation
        assertNotNull(created);
        assertEquals("osm-99", created.getSlug());
        ArgumentCaptor<Destination> captor = ArgumentCaptor.forClass(Destination.class);
        verify(destinationRepository).save(captor.capture());
        assertEquals(150, captor.getValue().getDailyGoogleCalls());
        assertEquals(new BigDecimal("2.5"), captor.getValue().getPeakMultiplier());
    }

    @Test
    @DisplayName("Unauthenticated discover does not look up OSM or create a destination")
    void unauthenticatedEnsureDoesNotProvision() {
        // cenary
        when(destinationRepository.findAll()).thenReturn(List.of());
        when(currentUserPort.getCurrentUserId()).thenReturn(null);
        DestinationProvisionService service = service();

        // action
        Destination created = service.ensure(-23.5614, -46.6559);

        // validation
        assertNull(created);
        verify(boundaryPort, never()).findMunicipality(-23.5614, -46.6559);
        verify(destinationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Daily destination cap skips a new municipality")
    void dailyCapSkipsNewMunicipality() {
        // cenary
        when(currentUserPort.getCurrentUserId()).thenReturn(9L);
        when(destinationRepository.findAll()).thenReturn(List.of());
        when(destinationRepository.countProvisionedSince(any())).thenReturn(20);
        DestinationProvisionService service = service();

        // action
        Destination created = service.ensure(-23.5614, -46.6559);

        // validation
        assertNull(created);
        verify(boundaryPort, never()).findMunicipality(-23.5614, -46.6559);
        verify(destinationRepository, never()).save(any());
    }

    @Test
    @DisplayName("OSM failure does not create a destination")
    void osmFailureDoesNotCreateDestination() {
        // cenary
        when(currentUserPort.getCurrentUserId()).thenReturn(9L);
        when(destinationRepository.findAll()).thenReturn(List.of());
        when(boundaryPort.findMunicipality(-23.5614, -46.6559))
                .thenThrow(new IllegalStateException("timeout"));
        DestinationProvisionService service = service();

        // action
        Destination created = service.ensure(-23.5614, -46.6559);

        // validation
        assertNull(created);
        verify(destinationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Catch-up lookup cap counts failed Overpass attempts")
    void lookupCapCountsFailedAttempts() {
        // cenary
        when(destinationRepository.findAll()).thenReturn(List.of());
        when(boundaryPort.findMunicipality(
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyDouble()))
                .thenThrow(new IllegalStateException("timeout"));
        DestinationProvisionService service = service();
        java.util.ArrayList<br.voy.domain.entity.Place> places = new java.util.ArrayList<>();
        for (int i = 0; i < 25; i++) {
            places.add(
                    br.voy.domain.entity.Place.builder()
                            .latitude(-23.56 - (i * 0.01))
                            .longitude(-46.65)
                            .build());
        }

        // action
        int lookups = service.provisionMissing(places, 20);

        // validation
        assertEquals(20, lookups);
        verify(boundaryPort, org.mockito.Mockito.times(20))
                .findMunicipality(
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyDouble());
    }

    private DestinationProvisionService service() {
        return new DestinationProvisionService(
                destinationRepository,
                new DestinationResolver(br.voy.testsupport.GeoJsonPolygons::parse),
                boundaryPort,
                currentUserPort,
                null,
                true,
                20);
    }
}
