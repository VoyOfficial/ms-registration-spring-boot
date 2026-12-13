package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.Curator;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceCuration;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.exception.CuratorNotAuthorizedException;
import br.voy.domain.exception.CuratorPlaceDuplicateException;
import br.voy.domain.exception.CuratorUnauthenticatedException;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.repository.CuratorRepository;
import br.voy.domain.repository.PlaceCurationRepository;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.PlaceSourceLinkRepository;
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
                        curatorRepository,
                        placeRepository,
                        linkRepository,
                        curationRepository,
                        new LocalScoreCalculator());
    }

    @Test
    @DisplayName("A curator creates a local place and a curation row")
    void curatorSetsLocalAndRecordsCuration() {
        when(currentUserPort.getCurrentUserId()).thenReturn(7L);
        when(curatorRepository.findActiveByUserId(7L))
                .thenReturn(Optional.of(Curator.builder().id(3L).userId(7L).active(true).build()));
        when(placeRepository.findPlacesByNameContaining("Cafe")).thenReturn(java.util.List.of());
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
        ArgumentCaptor<PlaceCuration> curation = ArgumentCaptor.forClass(PlaceCuration.class);
        org.mockito.Mockito.verify(curationRepository).save(curation.capture());
        assertEquals(11L, curation.getValue().getPlaceId());
        assertEquals(3L, curation.getValue().getCuratorId());
        assertEquals("LOCAL", curation.getValue().getVerdict());
        assertEquals("family", curation.getValue().getNote());
    }

    @Test
    @DisplayName("Linking an existing place keeps its origin")
    void linksWithoutChangingOrigin() {
        Place existing =
                Place.builder()
                        .id(4L)
                        .name("Cafe")
                        .origin(PlaceOrigin.OSM)
                        .latitude(-29.37)
                        .longitude(-50.87)
                        .build();
        when(currentUserPort.getCurrentUserId()).thenReturn(7L);
        when(curatorRepository.findActiveByUserId(7L))
                .thenReturn(Optional.of(Curator.builder().id(3L).userId(7L).active(true).build()));
        when(placeRepository.findPlacesByNameContaining("Cafe"))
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
    }

    @Test
    @DisplayName("Anonymous and non-curator callers are rejected")
    void requiresLoginAndRole() {
        when(currentUserPort.getCurrentUserId()).thenReturn(null);
        assertThrows(
                CuratorUnauthenticatedException.class,
                () -> service.curate(Place.builder().name("Cafe").build(), "LOCAL", null, null));

        when(currentUserPort.getCurrentUserId()).thenReturn(8L);
        when(curatorRepository.findActiveByUserId(8L)).thenReturn(Optional.empty());
        assertThrows(
                CuratorNotAuthorizedException.class,
                () ->
                        service.curate(
                                Place.builder().name("Cafe").latitude(1).longitude(1).build(),
                                "LOCAL",
                                null,
                                null));
    }

    @Test
    @DisplayName("A second verdict from the same curator conflicts")
    void duplicateCurationConflicts() {
        when(currentUserPort.getCurrentUserId()).thenReturn(7L);
        when(curatorRepository.findActiveByUserId(7L))
                .thenReturn(Optional.of(Curator.builder().id(3L).userId(7L).active(true).build()));
        when(placeRepository.findPlacesByNameContaining("Cafe"))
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
    @DisplayName("listMine returns the places this curator recorded")
    void listMineReturnsRecordedPlaces() {
        when(currentUserPort.getCurrentUserId()).thenReturn(7L);
        when(curatorRepository.findActiveByUserId(7L))
                .thenReturn(Optional.of(Curator.builder().id(3L).userId(7L).active(true).build()));
        when(curationRepository.findByCuratorId(3L))
                .thenReturn(
                        java.util.List.of(
                                br.voy.domain.entity.PlaceCuration.builder()
                                        .placeId(11L)
                                        .curatorId(3L)
                                        .verdict("LOCAL")
                                        .build()));
        when(placeRepository.findPlaceById(11L))
                .thenReturn(Optional.of(Place.builder().id(11L).name("Cafe").local(true).build()));

        java.util.List<Place> mine = service.listMine();

        assertEquals(1, mine.size());
        assertEquals("Cafe", mine.get(0).getName());
        assertTrue(mine.get(0).isLocal());
    }
}
