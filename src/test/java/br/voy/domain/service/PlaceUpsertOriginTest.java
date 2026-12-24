package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceDetails;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.repository.PlaceRepository;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PlaceUpsertOriginTest {

    @Mock private PlaceRepository placeRepository;
    @Mock private GooglePlacesPort googlePlacesPort;

    @Test
    @DisplayName("Geocoding fills a known place and does not discover a new one")
    void geocodeDoesNotDiscover() {
        Place existing =
                Place.builder()
                        .id(8L)
                        .name("Known")
                        .city("City")
                        .origin(PlaceOrigin.CADASTUR)
                        .build();
        when(placeRepository.findPlaceById(8L)).thenReturn(Optional.of(existing));
        when(placeRepository.savePlace(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(googlePlacesPort.getPlaceFromText("Known", "City"))
                .thenReturn(PlaceDetails.builder().latitude(-29.2).longitude(-50.2).build());
        PlacePersistService persist = new PlacePersistService();
        org.springframework.test.util.ReflectionTestUtils.setField(
                persist, "placeRepository", placeRepository);
        org.springframework.test.util.ReflectionTestUtils.setField(
                persist, "ownBasePlaceMatcher", new OwnBasePlaceMatcher(placeRepository, null));
        PlaceEnrichmentService enrichment =
                new PlaceEnrichmentService(placeRepository, persist, googlePlacesPort);

        Place saved = enrichment.geocodeIfMissing(existing);

        assertSame(PlaceOrigin.CADASTUR, saved.getOrigin());
        assertEquals(8L, saved.getId());
        assertEquals(-29.2, saved.getLatitude());
        verify(placeRepository, times(1)).savePlace(any());
        verify(googlePlacesPort, org.mockito.Mockito.never())
                .getNearbyPlaces(any(), any(), any(), any());
    }
}
