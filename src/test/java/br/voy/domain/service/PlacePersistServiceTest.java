package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.PlaceSourceLinkRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PlacePersistServiceTest {

    @Mock private PlaceRepository placeRepository;

    @Mock private PlaceSourceLinkRepository linkRepository;

    @InjectMocks private PlacePersistService persistService;

    @Test
    @DisplayName("Should save place when it does not exist")
    void shouldSavePlaceWhenNotExists() {
        Place place = createTestPlace("Test Place", null);
        when(placeRepository.findPlaceByGooglePlaceId("google123")).thenReturn(Optional.empty());
        when(placeRepository.savePlace(any(Place.class))).thenReturn(place);

        persistService.saveIfAbsent(place);

        ArgumentCaptor<Place> captor = ArgumentCaptor.forClass(Place.class);
        verify(placeRepository).savePlace(captor.capture());
        Place stored = captor.getValue();
        assertEquals(PlaceOrigin.GOOGLE, stored.getOrigin());
        assertNotNull(stored.getGoogleSyncedAt());
        assertNotNull(stored.getGoogleExpiresAt());
        assertTrue(stored.getGoogleExpiresAt().isAfter(LocalDateTime.now().plusDays(29)));
        assertTrue(stored.getGoogleExpiresAt().isBefore(LocalDateTime.now().plusDays(31)));
    }

    @Test
    @DisplayName("Should skip place when it already exists")
    void shouldSkipPlaceWhenAlreadyExists() {
        Place existingPlace = createTestPlace("Existing Place", 1L);
        Place newPlace = createTestPlace("New Place", null);

        when(placeRepository.findPlaceByGooglePlaceId("google123"))
                .thenReturn(Optional.of(existingPlace));

        persistService.saveIfAbsent(newPlace);

        verify(placeRepository, never()).savePlace(any(Place.class));
    }

    @Test
    @DisplayName(
            "Own-base match skips a closer PENDING_REVIEW twin and loads Google links in one batch")
    void ownBaseMatchSkipsCloserPendingReviewTwin() {
        Place incoming = ownBaseIncoming("Review Cafe", "ChIJ-review", -29.507, -51.007);
        Place hidden =
                ownBaseCandidate(
                        1L, "Review Cafe", PlaceVisibility.PENDING_REVIEW, -29.507, -51.007);
        Place published =
                ownBaseCandidate(2L, "Review Cafe", PlaceVisibility.PUBLISHED, -29.50736, -51.007);
        stubOwnBaseLookup("ChIJ-review", "Review Cafe", List.of(hidden, published));

        Optional<Place> found = persistService.findExisting(incoming);

        assertEquals(2L, found.orElseThrow().getId());
        verify(linkRepository).findByPlaceIds(anyList());
        verify(linkRepository, never()).findByPlaceId(any());
    }

    @Test
    @DisplayName("Own-base match treats a null visibility as published")
    void ownBaseMatchTreatsNullVisibilityAsPublished() {
        Place incoming = ownBaseIncoming("Null Cafe", "ChIJ-null-vis", -29.509, -51.009);
        Place published = ownBaseCandidate(3L, "Null Cafe", null, -29.509, -51.009);
        stubOwnBaseLookup("ChIJ-null-vis", "Null Cafe", List.of(published));

        Optional<Place> found = persistService.findExisting(incoming);

        assertEquals(3L, found.orElseThrow().getId());
        verify(linkRepository).findByPlaceIds(anyList());
    }

    @Test
    @DisplayName("Should propagate exception when save fails")
    void shouldPropagateExceptionWhenSaveFails() {
        Place place = createTestPlace("Error Place", null);
        when(placeRepository.findPlaceByGooglePlaceId("google123")).thenReturn(Optional.empty());
        when(placeRepository.savePlace(any(Place.class)))
                .thenThrow(new RuntimeException("Database error"));

        assertThrows(RuntimeException.class, () -> persistService.saveIfAbsent(place));
    }

    private Place createTestPlace(String name, Long id) {
        return Place.builder()
                .id(id)
                .name(name)
                .googlePlaceId("google123")
                .latitude(-23.5505)
                .longitude(-46.6333)
                .createdAt(LocalDate.now())
                .photos(List.of())
                .build();
    }

    private void stubOwnBaseLookup(String googlePlaceId, String name, List<Place> named) {
        when(placeRepository.findPlaceByGooglePlaceId(googlePlaceId)).thenReturn(Optional.empty());
        when(linkRepository.findBySourceAndExternalId(PlaceSource.GOOGLE, googlePlaceId))
                .thenReturn(Optional.empty());
        when(placeRepository.findPlacesByNameContaining(name)).thenReturn(named);
        when(linkRepository.findByPlaceIds(anyList())).thenReturn(List.of());
    }

    private static Place ownBaseIncoming(
            String name, String googlePlaceId, double latitude, double longitude) {
        return Place.builder()
                .name(name)
                .googlePlaceId(googlePlaceId)
                .latitude(latitude)
                .longitude(longitude)
                .build();
    }

    private static Place ownBaseCandidate(
            Long id, String name, PlaceVisibility visibility, double latitude, double longitude) {
        return Place.builder()
                .id(id)
                .name(name)
                .origin(PlaceOrigin.OSM)
                .visibility(visibility)
                .latitude(latitude)
                .longitude(longitude)
                .build();
    }
}
