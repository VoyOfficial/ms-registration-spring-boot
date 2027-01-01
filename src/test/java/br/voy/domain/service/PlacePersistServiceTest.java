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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PlacePersistServiceTest {

    @Mock private PlaceRepository placeRepository;

    @Mock private PlaceSourceLinkRepository linkRepository;

    private PlacePersistService persistService;

    @org.junit.jupiter.api.BeforeEach
    void setUpPersist() {
        persistService = new PlacePersistService();
        org.springframework.test.util.ReflectionTestUtils.setField(
                persistService, "placeRepository", placeRepository);
        org.springframework.test.util.ReflectionTestUtils.setField(
                persistService, "linkRepository", linkRepository);
        org.springframework.test.util.ReflectionTestUtils.setField(
                persistService,
                "ownBasePlaceMatcher",
                new OwnBasePlaceMatcher(placeRepository, linkRepository));
        PublishedPlaceAddressMatcher addressMatcher =
                new PublishedPlaceAddressMatcher(placeRepository);
        org.springframework.test.util.ReflectionTestUtils.setField(
                persistService, "publishedPlaceAddressMatcher", addressMatcher);
        org.springframework.test.util.ReflectionTestUtils.setField(
                persistService,
                "publishedPlaceFinder",
                new PublishedPlaceFinder(
                        new OwnBasePlaceMatcher(placeRepository, linkRepository), addressMatcher));
    }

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
        stubOwnBaseLookup("ChIJ-review", List.of(hidden, published));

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
        stubOwnBaseLookup("ChIJ-null-vis", List.of(published));

        Optional<Place> found = persistService.findExisting(incoming);

        assertEquals(3L, found.orElseThrow().getId());
        verify(linkRepository).findByPlaceIds(anyList());
    }

    @Test
    @DisplayName("findExisting follows a merged Google row to the published survivor")
    void findExistingFollowsPublishedSurvivor() {
        Place incoming = ownBaseIncoming("Merge Cafe", "ChIJ-merge-follow", -29.37, -50.87);
        Place absorbed =
                Place.builder()
                        .id(10L)
                        .name("Merge Cafe")
                        .googlePlaceId("ChIJ-merge-follow")
                        .mergedIntoId(11L)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .build();
        Place survivor =
                Place.builder()
                        .id(11L)
                        .name("Merge Cafe")
                        .origin(PlaceOrigin.OSM)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .build();
        when(placeRepository.findPlaceByGooglePlaceId("ChIJ-merge-follow"))
                .thenReturn(Optional.of(absorbed));
        when(placeRepository.findPlaceById(11L)).thenReturn(Optional.of(survivor));

        Optional<Place> found = persistService.findExisting(incoming);

        assertEquals(11L, found.orElseThrow().getId());
    }

    @Test
    @DisplayName("findExisting returns empty when the survivor is missing or unpublished")
    void findExistingRejectsMissingOrUnpublishedSurvivor() {
        Place incoming = ownBaseIncoming("Gone Cafe", "ChIJ-gone", -29.37, -50.87);
        Place absorbed =
                Place.builder()
                        .id(12L)
                        .googlePlaceId("ChIJ-gone")
                        .mergedIntoId(13L)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
        when(placeRepository.findPlaceByGooglePlaceId("ChIJ-gone"))
                .thenReturn(Optional.of(absorbed));
        when(placeRepository.findPlaceById(13L)).thenReturn(Optional.empty());

        assertThrows(
                br.voy.domain.exception.PlacePersistenceConflictException.class,
                () -> persistService.findExisting(incoming));

        Place hiddenSurvivor =
                Place.builder()
                        .id(13L)
                        .visibility(PlaceVisibility.PENDING_REVIEW)
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .build();
        when(placeRepository.findPlaceById(13L)).thenReturn(Optional.of(hiddenSurvivor));

        assertThrows(
                br.voy.domain.exception.PlacePersistenceConflictException.class,
                () -> persistService.findExisting(incoming));
    }

    @Test
    @DisplayName("findExisting returns empty when merged_into_id cycles")
    void findExistingRejectsMergeCycle() {
        Place incoming = ownBaseIncoming("Cycle Cafe", "ChIJ-cycle", -29.37, -50.87);
        Place left =
                Place.builder()
                        .id(14L)
                        .googlePlaceId("ChIJ-cycle")
                        .mergedIntoId(15L)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
        Place right =
                Place.builder()
                        .id(15L)
                        .mergedIntoId(14L)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
        when(placeRepository.findPlaceByGooglePlaceId("ChIJ-cycle")).thenReturn(Optional.of(left));
        when(placeRepository.findPlaceById(15L)).thenReturn(Optional.of(right));
        when(placeRepository.findPlaceById(14L)).thenReturn(Optional.of(left));

        assertThrows(
                br.voy.domain.exception.PlacePersistenceConflictException.class,
                () -> persistService.findExisting(incoming));
    }

    @Test
    @DisplayName("Own-base match accepts case and accent variants of the same name")
    void ownBaseMatchAcceptsCaseAndAccentVariants() {
        Place incoming = ownBaseIncoming("cafe colonial", "ChIJ-case", -29.37, -50.87);
        Place published =
                ownBaseCandidate(21L, "Café Colonial", PlaceVisibility.PUBLISHED, -29.37, -50.87);
        stubOwnBaseLookup("ChIJ-case", List.of(published));

        Optional<Place> found = persistService.findExisting(incoming);

        assertEquals(21L, found.orElseThrow().getId());
    }

    @Test
    @DisplayName("findExisting keeps an unmerged unpublished row that already holds the Google id")
    void findExistingKeepsUnmergedUnpublishedGoogleHolder() {
        Place incoming = ownBaseIncoming("Hidden Cafe", "ChIJ-hidden-holder", -29.37, -50.87);
        Place hidden =
                Place.builder()
                        .id(16L)
                        .name("Hidden Cafe")
                        .googlePlaceId("ChIJ-hidden-holder")
                        .visibility(PlaceVisibility.PENDING_REVIEW)
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .build();
        when(placeRepository.findPlaceByGooglePlaceId("ChIJ-hidden-holder"))
                .thenReturn(Optional.of(hidden));

        Optional<Place> found = persistService.findExisting(incoming);

        assertEquals(16L, found.orElseThrow().getId());
        assertEquals(PlaceVisibility.PENDING_REVIEW, found.orElseThrow().getVisibility());
    }

    @Test
    @DisplayName(
            "Upsert does not insert a second row when the Google id sits on an unpublished survivor")
    void upsertDoesNotDuplicateGoogleIdOnUnpublishedSurvivor() {
        Place incoming = ownBaseIncoming("Hidden Survivor", "ChIJ-hidden-survivor", -29.37, -50.87);
        Place absorbed =
                Place.builder()
                        .id(17L)
                        .googlePlaceId("ChIJ-hidden-survivor")
                        .mergedIntoId(18L)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
        Place hiddenSurvivor =
                Place.builder().id(18L).visibility(PlaceVisibility.PENDING_REVIEW).build();
        when(placeRepository.findPlaceByGooglePlaceId("ChIJ-hidden-survivor"))
                .thenReturn(Optional.of(absorbed));
        when(placeRepository.findPlaceById(18L)).thenReturn(Optional.of(hiddenSurvivor));

        assertThrows(
                br.voy.domain.exception.PlacePersistenceConflictException.class,
                () -> persistService.upsertPreservingOrigin(incoming));
        verify(placeRepository, never()).savePlace(any(Place.class));
    }

    @Test
    @DisplayName("Upsert keeps the stored name when the address matcher joins a translated name")
    void upsertKeepsStoredNameOnAddressMatch() {
        Place stored =
                Place.builder()
                        .id(21L)
                        .name("fonte local")
                        .address("Rua das Flores, 100")
                        .category("tourist_attraction")
                        .origin(PlaceOrigin.GOOGLE)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .googlePlaceId("ChIJ-stored")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .build();
        Place incoming =
                Place.builder()
                        .name("eternal love spring")
                        .address("Rua das Flores, 100")
                        .category("tourist_attraction")
                        .googlePlaceId("ChIJ-incoming")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .build();
        when(placeRepository.findPlaceByGooglePlaceId("ChIJ-incoming"))
                .thenReturn(Optional.empty());
        when(linkRepository.findBySourceAndExternalId(PlaceSource.GOOGLE, "ChIJ-incoming"))
                .thenReturn(Optional.empty());
        when(placeRepository.findOwnBaseCandidates(
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of());
        when(placeRepository.findResolvablePlacesWithoutPhotosNear(
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of(stored));
        when(placeRepository.savePlace(any(Place.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Place saved = persistService.upsertPreservingOrigin(incoming);

        assertEquals(21L, saved.getId());
        assertEquals("fonte local", saved.getName());
        verify(placeRepository, never())
                .savePlace(org.mockito.ArgumentMatchers.argThat(place -> place.getId() == null));
    }

    @Test
    @DisplayName("saveIfAbsent does not insert a cross-language duplicate at the same address")
    void saveIfAbsentDoesNotInsertCrossLanguageDuplicate() {
        Place stored =
                Place.builder()
                        .id(22L)
                        .name("fonte local")
                        .address("Rua das Flores, 100")
                        .category("tourist_attraction")
                        .origin(PlaceOrigin.GOOGLE)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .googlePlaceId("ChIJ-stored-2")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .build();
        Place incoming =
                Place.builder()
                        .name("eternal love spring")
                        .address("Rua das Flores, 100")
                        .category("tourist_attraction")
                        .googlePlaceId("ChIJ-incoming-2")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .build();
        when(placeRepository.findPlaceByGooglePlaceId("ChIJ-incoming-2"))
                .thenReturn(Optional.empty());
        when(linkRepository.findBySourceAndExternalId(PlaceSource.GOOGLE, "ChIJ-incoming-2"))
                .thenReturn(Optional.empty());
        when(placeRepository.findOwnBaseCandidates(
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of());
        when(placeRepository.findResolvablePlacesWithoutPhotosNear(
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of(stored));

        persistService.saveIfAbsent(incoming);

        verify(placeRepository, never()).savePlace(any(Place.class));
    }

    @Test
    @DisplayName("Upsert keeps the stored name when a specific-type twin is 96 m away")
    void upsertKeepsStoredNameOnAddressMatchAtExactDistance() {
        // cenary
        Place stored = seedWithoutTypes(31L, "ChIJ-stored-96");
        Place incoming = googleTwinWithSpecificType("ChIJ-incoming-96");
        stubAddressLookup("ChIJ-incoming-96", stored);
        when(placeRepository.savePlace(any(Place.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // action
        Place saved = persistService.upsertPreservingOrigin(incoming);

        // validation
        assertEquals(31L, saved.getId());
        assertEquals("fonte local", saved.getName());
        verify(placeRepository, never())
                .savePlace(org.mockito.ArgumentMatchers.argThat(place -> place.getId() == null));
    }

    @Test
    @DisplayName("saveIfAbsent does not insert a specific-type twin 96 m away")
    void saveIfAbsentDoesNotInsertSpecificTypeTwinAtExactDistance() {
        // cenary
        Place stored = seedWithoutTypes(32L, "ChIJ-stored-96b");
        Place incoming = googleTwinWithSpecificType("ChIJ-incoming-96b");
        stubAddressLookup("ChIJ-incoming-96b", stored);

        // action
        persistService.saveIfAbsent(incoming);

        // validation
        verify(placeRepository, never()).savePlace(any(Place.class));
    }

    @Test
    @DisplayName("Upsert inserts when only category matches at 96 m")
    void upsertInsertsWhenOnlyCategoryMatchesAtNinetySixMeters() {
        // cenary
        Place stored =
                seedWithoutTypes(33L, "ChIJ-stored-96c").toBuilder()
                        .category("cafe")
                        .googleTypes(null)
                        .build();
        Place incoming =
                googleTwinWithSpecificType("ChIJ-incoming-96c").toBuilder()
                        .category("cafe")
                        .googleTypes(null)
                        .build();
        stubAddressLookup("ChIJ-incoming-96c", stored);
        when(placeRepository.savePlace(any(Place.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // action
        persistService.upsertPreservingOrigin(incoming);

        // validation
        verify(placeRepository)
                .savePlace(org.mockito.ArgumentMatchers.argThat(place -> place.getId() == null));
    }

    @Test
    @DisplayName("Upsert updates the display name when the Google place id matches")
    void upsertUpdatesNameOnGooglePlaceIdMatch() {
        Place stored =
                Place.builder()
                        .id(23L)
                        .name("fonte local")
                        .address("Rua das Flores, 100")
                        .category("tourist_attraction")
                        .origin(PlaceOrigin.GOOGLE)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .googlePlaceId("ChIJ-same")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .build();
        Place incoming =
                Place.builder()
                        .name("eternal love spring")
                        .address("Rua das Flores, 100")
                        .category("tourist_attraction")
                        .googlePlaceId("ChIJ-same")
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .build();
        when(placeRepository.findPlaceByGooglePlaceId("ChIJ-same")).thenReturn(Optional.of(stored));
        when(placeRepository.savePlace(any(Place.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Place saved = persistService.upsertPreservingOrigin(incoming);

        assertEquals(23L, saved.getId());
        assertEquals("eternal love spring", saved.getName());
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

    private void stubOwnBaseLookup(String googlePlaceId, List<Place> named) {
        when(placeRepository.findPlaceByGooglePlaceId(googlePlaceId)).thenReturn(Optional.empty());
        when(linkRepository.findBySourceAndExternalId(PlaceSource.GOOGLE, googlePlaceId))
                .thenReturn(Optional.empty());
        when(placeRepository.findOwnBaseCandidates(
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(named);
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

    private void stubAddressLookup(String googlePlaceId, Place stored) {
        when(placeRepository.findPlaceByGooglePlaceId(googlePlaceId)).thenReturn(Optional.empty());
        when(linkRepository.findBySourceAndExternalId(PlaceSource.GOOGLE, googlePlaceId))
                .thenReturn(Optional.empty());
        when(placeRepository.findOwnBaseCandidates(
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of());
        when(placeRepository.findResolvablePlacesWithoutPhotosNear(
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of(stored));
    }

    private static Place seedWithoutTypes(long id, String googlePlaceId) {
        return Place.builder()
                .id(id)
                .name("fonte local")
                .address("Av. Borges de Medeiros, 2659")
                .origin(PlaceOrigin.GOOGLE)
                .visibility(PlaceVisibility.PUBLISHED)
                .googlePlaceId(googlePlaceId)
                .latitude(-29.37855)
                .longitude(-50.8744)
                .build();
    }

    private static Place googleTwinWithSpecificType(String googlePlaceId) {
        return Place.builder()
                .name("eternal love spring")
                .address("Avenida Borges de Medeiros, 2659")
                .googleTypes("establishment,point_of_interest,tourist_attraction")
                .googlePlaceId(googlePlaceId)
                .latitude(-29.3794017)
                .longitude(-50.8742479)
                .build();
    }
}
