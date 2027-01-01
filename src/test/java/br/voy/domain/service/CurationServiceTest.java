package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.Curator;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceCuration;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.RoleName;
import br.voy.domain.exception.CuratorPlaceDuplicateException;
import br.voy.domain.exception.ForbiddenException;
import br.voy.domain.exception.UnauthenticatedException;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.repository.CuratorRepository;
import br.voy.domain.repository.PlaceCurationRepository;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.PlaceSourceLinkRepository;
import br.voy.domain.repository.RoleRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CurationServiceTest {

    @Mock private CurrentUserPort currentUserPort;
    @Mock private RoleRepository roleRepository;
    @Mock private CuratorRepository curatorRepository;
    @Mock private PlaceRepository placeRepository;
    @Mock private PlaceSourceLinkRepository linkRepository;
    @Mock private PlaceCurationRepository curationRepository;

    private CurationService service;

    @BeforeEach
    void setUp() {
        service =
                new CurationService(
                        currentUserPort,
                        roleRepository,
                        curatorRepository,
                        placeRepository,
                        linkRepository,
                        curationRepository,
                        new LocalScoreCalculator());
    }

    @Test
    @DisplayName("A curator creates a local place and a curation row")
    void curatorSetsLocalAndRecordsCuration() {
        givenActiveCurator(7L, 3L);
        when(placeRepository.findOwnBaseCandidates(
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(java.util.List.of());
        when(placeRepository.savePlace(any()))
                .thenAnswer(
                        invocation ->
                                ((Place) invocation.getArgument(0)).toBuilder().id(11L).build());
        when(curationRepository.findByPlaceIdAndCuratorId(11L, 3L)).thenReturn(Optional.empty());

        Place saved =
                service.curate(
                        Place.builder().name("Cafe").latitude(-29.37).longitude(-50.87).build(),
                        "LOCAL",
                        "family",
                        null);

        assertTrue(saved.isLocal());
        assertEquals(PlaceOrigin.CURATOR, saved.getOrigin());
        assertFalse(saved.isChain());
        ArgumentCaptor<PlaceCuration> curation = ArgumentCaptor.forClass(PlaceCuration.class);
        org.mockito.Mockito.verify(curationRepository).save(curation.capture());
        assertEquals(11L, curation.getValue().getPlaceId());
        assertEquals(3L, curation.getValue().getCuratorId());
        assertEquals("LOCAL", curation.getValue().getVerdict());
        assertEquals("family", curation.getValue().getNote());
    }

    @Test
    @DisplayName("A curator create ignores an incoming chain flag")
    void curatorCreateNeverWritesChain() {
        givenActiveCurator(7L, 3L);
        when(placeRepository.findOwnBaseCandidates(
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(java.util.List.of());
        when(placeRepository.savePlace(any()))
                .thenAnswer(
                        invocation ->
                                ((Place) invocation.getArgument(0)).toBuilder().id(13L).build());
        when(curationRepository.findByPlaceIdAndCuratorId(13L, 3L)).thenReturn(Optional.empty());

        Place saved =
                service.curate(
                        Place.builder()
                                .name("Cafe")
                                .latitude(-29.37)
                                .longitude(-50.87)
                                .chain(true)
                                .build(),
                        "LOCAL",
                        "family",
                        null);

        assertFalse(saved.isChain());
        ArgumentCaptor<Place> persisted = ArgumentCaptor.forClass(Place.class);
        org.mockito.Mockito.verify(placeRepository, org.mockito.Mockito.atLeastOnce())
                .savePlace(persisted.capture());
        for (Place written : persisted.getAllValues()) {
            assertFalse(written.isChain());
        }
    }

    @Test
    @DisplayName("Linking an existing place keeps its origin")
    void linksWithoutChangingOrigin() {
        Place existing =
                Place.builder()
                        .id(4L)
                        .name("Cafe")
                        .origin(PlaceOrigin.OSM)
                        .chain(true)
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .build();
        givenActiveCurator(7L, 3L);
        when(placeRepository.findOwnBaseCandidates(
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(java.util.List.of(existing));
        when(curationRepository.findByPlaceIdAndCuratorId(4L, 3L)).thenReturn(Optional.empty());
        when(placeRepository.savePlace(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Place saved =
                service.curate(
                        Place.builder().name("Cafe").latitude(-29.37).longitude(-50.87).build(),
                        "LOCAL",
                        "note",
                        null);

        assertEquals(PlaceOrigin.OSM, saved.getOrigin());
        assertEquals(4L, saved.getId());
        assertTrue(saved.isLocal());
        assertTrue(saved.isChain());
    }

    @Test
    @DisplayName("A non-LOCAL verdict is stored and does not mark the place local")
    void nonLocalVerdictDoesNotProveLocal() {
        givenActiveCurator(7L, 3L);
        when(placeRepository.findOwnBaseCandidates(
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(java.util.List.of());
        when(placeRepository.savePlace(any()))
                .thenAnswer(
                        invocation ->
                                ((Place) invocation.getArgument(0)).toBuilder().id(12L).build());
        when(curationRepository.findByPlaceIdAndCuratorId(12L, 3L)).thenReturn(Optional.empty());

        Place saved =
                service.curate(
                        Place.builder().name("Cafe").latitude(-29.37).longitude(-50.87).build(),
                        "NOT_LOCAL",
                        "tourist trap",
                        null);

        assertFalse(saved.isLocal());
        ArgumentCaptor<PlaceCuration> curation = ArgumentCaptor.forClass(PlaceCuration.class);
        org.mockito.Mockito.verify(curationRepository).save(curation.capture());
        assertEquals("NOT_LOCAL", curation.getValue().getVerdict());
    }

    @Test
    @DisplayName("Anonymous and non-curator callers are rejected")
    void requiresLoginAndRole() {
        when(currentUserPort.getCurrentUserId()).thenReturn(null);
        assertThrows(
                UnauthenticatedException.class,
                () -> service.curate(Place.builder().name("Cafe").build(), "LOCAL", null, null));

        when(currentUserPort.getCurrentUserId()).thenReturn(8L);
        when(roleRepository.hasRole(8L, RoleName.CURATOR)).thenReturn(false);
        assertThrows(
                ForbiddenException.class,
                () ->
                        service.curate(
                                Place.builder().name("Cafe").latitude(1).longitude(1).build(),
                                "LOCAL",
                                null,
                                null));
    }

    @Test
    @DisplayName("Curator matching skips a hidden twin and keeps the closest published row")
    void curatorMatchSkipsHiddenTwinAndPicksClosest() {
        givenActiveCurator(7L, 3L);
        Place hidden =
                Place.builder()
                        .id(8L)
                        .name("Cafe")
                        .origin(PlaceOrigin.OSM)
                        .visibility(br.voy.domain.entity.PlaceVisibility.PENDING_REVIEW)
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .build();
        Place published =
                Place.builder()
                        .id(9L)
                        .name("Cafe")
                        .origin(PlaceOrigin.OSM)
                        .visibility(br.voy.domain.entity.PlaceVisibility.PUBLISHED)
                        .latitude(-29.3702)
                        .longitude(-50.87)
                        .build();
        when(placeRepository.findOwnBaseCandidates(
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(java.util.List.of(hidden, published));
        when(linkRepository.findByPlaceIds(org.mockito.ArgumentMatchers.anyList()))
                .thenReturn(java.util.List.of());
        when(curationRepository.findByPlaceIdAndCuratorId(9L, 3L)).thenReturn(Optional.empty());
        when(placeRepository.savePlace(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Place saved =
                service.curate(
                        Place.builder().name("Cafe").latitude(-29.37).longitude(-50.87).build(),
                        "LOCAL",
                        "note",
                        null);

        assertEquals(9L, saved.getId());
        assertTrue(saved.isLocal());
    }

    @Test
    @DisplayName("Curator source link follows a merged row to the published survivor")
    void curatorSourceLinkFollowsSurvivor() {
        givenActiveCurator(7L, 3L);
        Place absorbed =
                Place.builder()
                        .id(20L)
                        .name("Cafe")
                        .origin(PlaceOrigin.GOOGLE)
                        .mergedIntoId(21L)
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .build();
        Place survivor =
                Place.builder()
                        .id(21L)
                        .name("Cafe")
                        .origin(PlaceOrigin.OSM)
                        .visibility(br.voy.domain.entity.PlaceVisibility.PUBLISHED)
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .build();
        when(linkRepository.findBySourceAndExternalId(
                        br.voy.domain.entity.PlaceSource.OSM, "node/9"))
                .thenReturn(
                        Optional.of(
                                br.voy.domain.entity.PlaceSourceLink.builder()
                                        .placeId(20L)
                                        .source(br.voy.domain.entity.PlaceSource.OSM)
                                        .externalId("node/9")
                                        .build()));
        when(placeRepository.findPlaceById(20L)).thenReturn(Optional.of(absorbed));
        when(placeRepository.findPlaceById(21L)).thenReturn(Optional.of(survivor));
        when(curationRepository.findByPlaceIdAndCuratorId(21L, 3L)).thenReturn(Optional.empty());
        when(placeRepository.savePlace(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Place saved =
                service.curate(
                        Place.builder().name("Cafe").latitude(-29.37).longitude(-50.87).build(),
                        "LOCAL",
                        "note",
                        "OSM:node/9");

        assertEquals(21L, saved.getId());
        assertEquals(PlaceOrigin.OSM, saved.getOrigin());
    }

    @Test
    @DisplayName("Curator source link does not attach to an unpublished survivor")
    void curatorSourceLinkSkipsUnpublishedSurvivor() {
        givenActiveCurator(7L, 3L);
        Place absorbed =
                Place.builder()
                        .id(22L)
                        .name("Cafe")
                        .origin(PlaceOrigin.GOOGLE)
                        .mergedIntoId(23L)
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .build();
        Place hiddenSurvivor =
                Place.builder()
                        .id(23L)
                        .name("Cafe")
                        .origin(PlaceOrigin.OSM)
                        .visibility(br.voy.domain.entity.PlaceVisibility.PENDING_REVIEW)
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .build();
        when(linkRepository.findBySourceAndExternalId(
                        br.voy.domain.entity.PlaceSource.OSM, "node/10"))
                .thenReturn(
                        Optional.of(
                                br.voy.domain.entity.PlaceSourceLink.builder()
                                        .placeId(22L)
                                        .source(br.voy.domain.entity.PlaceSource.OSM)
                                        .externalId("node/10")
                                        .build()));
        when(placeRepository.findPlaceById(22L)).thenReturn(Optional.of(absorbed));
        when(placeRepository.findPlaceById(23L)).thenReturn(Optional.of(hiddenSurvivor));

        assertThrows(
                br.voy.domain.exception.PlacePersistenceConflictException.class,
                () ->
                        service.curate(
                                Place.builder()
                                        .name("Cafe")
                                        .latitude(-29.37)
                                        .longitude(-50.87)
                                        .build(),
                                "LOCAL",
                                "note",
                                "OSM:node/10"));
        org.mockito.Mockito.verify(placeRepository, org.mockito.Mockito.never()).savePlace(any());
    }

    @Test
    @DisplayName("A second verdict from the same curator conflicts")
    void duplicateCurationConflicts() {
        givenActiveCurator(7L, 3L);
        when(placeRepository.findOwnBaseCandidates(
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(
                        java.util.List.of(
                                Place.builder()
                                        .id(4L)
                                        .name("Cafe")
                                        .origin(PlaceOrigin.OSM)
                                        .latitude(-29.37)
                                        .longitude(-50.87)
                                        .build()));
        when(curationRepository.findByPlaceIdAndCuratorId(4L, 3L))
                .thenReturn(
                        Optional.of(br.voy.domain.entity.PlaceCuration.builder().id(1L).build()));

        assertThrows(
                CuratorPlaceDuplicateException.class,
                () ->
                        service.curate(
                                Place.builder()
                                        .name("Cafe")
                                        .latitude(-29.37)
                                        .longitude(-50.87)
                                        .build(),
                                "LOCAL",
                                null,
                                null));
    }

    @Test
    @DisplayName("A source link without a published survivor conflicts and does not insert")
    void sourceLinkWithoutPublishedSurvivorConflicts() {
        givenActiveCurator(7L, 3L);
        Place absorbed =
                Place.builder()
                        .id(30L)
                        .name("Cafe")
                        .mergedIntoId(31L)
                        .visibility(br.voy.domain.entity.PlaceVisibility.PUBLISHED)
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .build();
        when(linkRepository.findBySourceAndExternalId(
                        br.voy.domain.entity.PlaceSource.OSM, "node/missing"))
                .thenReturn(
                        Optional.of(
                                br.voy.domain.entity.PlaceSourceLink.builder()
                                        .placeId(30L)
                                        .source(br.voy.domain.entity.PlaceSource.OSM)
                                        .externalId("node/missing")
                                        .build()));
        when(placeRepository.findPlaceById(30L)).thenReturn(Optional.of(absorbed));
        when(placeRepository.findPlaceById(31L)).thenReturn(Optional.empty());

        assertThrows(
                br.voy.domain.exception.PlacePersistenceConflictException.class,
                () ->
                        service.curate(
                                Place.builder()
                                        .name("Cafe")
                                        .latitude(-29.37)
                                        .longitude(-50.87)
                                        .build(),
                                "LOCAL",
                                null,
                                "OSM:node/missing"));
        org.mockito.Mockito.verify(placeRepository, org.mockito.Mockito.never()).savePlace(any());
    }

    @Test
    @DisplayName("Curation links a cross-language name at the same address")
    void curationLinksCrossLanguageSameAddress() {
        Place existing =
                Place.builder()
                        .id(41L)
                        .name("fonte local")
                        .address("Rua das Flores, 100")
                        .category("tourist_attraction")
                        .origin(PlaceOrigin.GOOGLE)
                        .visibility(br.voy.domain.entity.PlaceVisibility.PUBLISHED)
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .build();
        givenActiveCurator(7L, 3L);
        when(placeRepository.findOwnBaseCandidates(
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(java.util.List.of());
        when(placeRepository.findResolvablePlacesWithoutPhotosNear(
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(java.util.List.of(existing));
        when(curationRepository.findByPlaceIdAndCuratorId(41L, 3L)).thenReturn(Optional.empty());
        when(placeRepository.savePlace(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Place saved =
                service.curate(
                        Place.builder()
                                .name("eternal love spring")
                                .address("Rua das Flores, 100")
                                .category("tourist_attraction")
                                .latitude(-29.37)
                                .longitude(-50.87)
                                .build(),
                        "LOCAL",
                        "note",
                        null);

        assertEquals(41L, saved.getId());
        assertEquals(PlaceOrigin.GOOGLE, saved.getOrigin());
        org.mockito.Mockito.verify(placeRepository, org.mockito.Mockito.never())
                .savePlace(org.mockito.ArgumentMatchers.argThat(place -> place.getId() == null));
    }

    @Test
    @DisplayName("Curation links a specific-type twin 96 m away from a blank seed")
    void curationLinksSpecificTypeTwinAtExactDistance() {
        // cenary
        Place existing =
                Place.builder()
                        .id(42L)
                        .name("fonte local")
                        .address("Av. Borges de Medeiros, 2659")
                        .origin(PlaceOrigin.GOOGLE)
                        .visibility(br.voy.domain.entity.PlaceVisibility.PUBLISHED)
                        .latitude(-29.37855)
                        .longitude(-50.8744)
                        .build();
        givenActiveCurator(7L, 3L);
        when(placeRepository.findOwnBaseCandidates(
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(java.util.List.of());
        when(placeRepository.findResolvablePlacesWithoutPhotosNear(
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyDouble(),
                        org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(java.util.List.of(existing));
        when(curationRepository.findByPlaceIdAndCuratorId(42L, 3L)).thenReturn(Optional.empty());
        when(placeRepository.savePlace(any())).thenAnswer(invocation -> invocation.getArgument(0));

        // action
        Place saved =
                service.curate(
                        Place.builder()
                                .name("eternal love spring")
                                .address("Avenida Borges de Medeiros, 2659")
                                .googleTypes("establishment,point_of_interest,tourist_attraction")
                                .latitude(-29.3794017)
                                .longitude(-50.8742479)
                                .build(),
                        "LOCAL",
                        "note",
                        null);

        // validation
        assertEquals(42L, saved.getId());
        assertEquals(PlaceOrigin.GOOGLE, saved.getOrigin());
        org.mockito.Mockito.verify(placeRepository, org.mockito.Mockito.never())
                .savePlace(org.mockito.ArgumentMatchers.argThat(place -> place.getId() == null));
    }

    private void givenActiveCurator(long userId, long curatorId) {
        when(currentUserPort.getCurrentUserId()).thenReturn(userId);
        when(roleRepository.hasRole(userId, RoleName.CURATOR)).thenReturn(true);
        when(curatorRepository.findActiveByUserId(userId))
                .thenReturn(
                        Optional.of(
                                Curator.builder()
                                        .id(curatorId)
                                        .userId(userId)
                                        .active(true)
                                        .build()));
    }
}
