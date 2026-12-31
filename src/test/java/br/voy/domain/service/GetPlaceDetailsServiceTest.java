package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceDetails;
import br.voy.domain.entity.PlacePhoto;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.entity.PlaceSourceLink;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.exception.PlaceMissingException;
import br.voy.domain.exception.googlePlaces.OverQueryLimitApiClientException;
import br.voy.domain.exception.googlePlaces.PlaceDetailsInvalidRequestApiClientException;
import br.voy.domain.exception.googlePlaces.PlaceDetailsNotFoundApiClientException;
import br.voy.domain.exception.googlePlaces.PlaceDetailsZeroResultsApiClientException;
import br.voy.domain.exception.googlePlaces.PlacesApiClientException;
import br.voy.domain.exception.googlePlaces.RequestDeniedApiClientException;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.PlaceSourceLinkRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class GetPlaceDetailsServiceTest {

    @Mock GooglePlacesPort googlePlacesPort;
    @Mock PlaceRepository placeRepository;
    @Mock PlaceSourceLinkRepository placeSourceLinkRepository;

    GetPlaceDetailsService service;

    @BeforeEach
    void setUp() {
        service = new GetPlaceDetailsService();
        ReflectionTestUtils.setField(service, "googlePlacesPort", googlePlacesPort);
        ReflectionTestUtils.setField(service, "placeRepository", placeRepository);
        ReflectionTestUtils.setField(
                service, "placeSourceLinkRepository", placeSourceLinkRepository);
        ReflectionTestUtils.setField(
                service,
                "ownBasePlaceMatcher",
                new OwnBasePlaceMatcher(placeRepository, placeSourceLinkRepository));
    }

    @Test
    @DisplayName("Must to get place details from local googlePlaceId without calling Google")
    void mustToGetPlaceDetailsFromLocalGooglePlaceIdWithoutCallingGoogle() {
        Place place = published(3L, "ChIJ-local", "Local Cafe");
        when(placeRepository.findPlaceByGooglePlaceId("ChIJ-local")).thenReturn(Optional.of(place));
        when(placeRepository.findAllPlacePhotoById(3L)).thenReturn(Optional.empty());

        PlaceDetails details = service.getPlaceDetails("ChIJ-local");

        assertEquals(3L, details.getId());
        assertEquals("ChIJ-local", details.getGooglePlaceId());
        assertEquals("Local Cafe", details.getName());
        assertEquals(List.of(), details.getBusinessHours());
        verify(googlePlacesPort, never()).getPlaceDetails(anyString());
    }

    @Test
    @DisplayName("Must to get place details from internal id without calling Google")
    void mustToGetPlaceDetailsFromInternalIdWithoutCallingGoogle() {
        Place place = published(3L, "ChIJ-local", "Local Cafe");
        when(placeRepository.findPlaceById(3L)).thenReturn(Optional.of(place));
        when(placeRepository.findAllPlacePhotoById(3L)).thenReturn(Optional.empty());

        PlaceDetails details = service.getPlaceDetails("3");

        assertEquals(3L, details.getId());
        verify(placeRepository, never()).findPlaceByGooglePlaceId(anyString());
        verify(googlePlacesPort, never()).getPlaceDetails(anyString());
    }

    @Test
    @DisplayName("Must to get place details from Google source link when column is empty")
    void mustToGetPlaceDetailsFromGoogleSourceLinkWhenColumnIsEmpty() {
        Place place = published(8L, null, "Linked Cafe");
        when(placeRepository.findPlaceByGooglePlaceId("ChIJ-link")).thenReturn(Optional.empty());
        when(placeSourceLinkRepository.findBySourceAndExternalId(PlaceSource.GOOGLE, "ChIJ-link"))
                .thenReturn(
                        Optional.of(
                                PlaceSourceLink.builder()
                                        .placeId(8L)
                                        .source(PlaceSource.GOOGLE)
                                        .externalId("ChIJ-link")
                                        .build()));
        when(placeRepository.findPlaceById(8L)).thenReturn(Optional.of(place));
        when(placeRepository.findAllPlacePhotoById(8L)).thenReturn(Optional.empty());

        PlaceDetails details = service.getPlaceDetails("ChIJ-link");

        assertEquals(8L, details.getId());
        verify(googlePlacesPort, never()).getPlaceDetails(anyString());
    }

    @Test
    @DisplayName("Don't should call Google when numeric id is missing")
    void dontShouldCallGoogleWhenNumericIdIsMissing() {
        when(placeRepository.findPlaceById(99L)).thenReturn(Optional.empty());

        assertThrows(PlaceMissingException.class, () -> service.getPlaceDetails("99"));

        verify(placeRepository, never()).findPlaceByGooglePlaceId(anyString());
        verify(googlePlacesPort, never()).getPlaceDetails(anyString());
    }

    @Test
    @DisplayName("Don't should call Google when local place is pending review")
    void dontShouldCallGoogleWhenLocalPlaceIsPendingReview() {
        Place pending =
                published(4L, "ChIJ-pending", "Hidden").toBuilder()
                        .visibility(PlaceVisibility.PENDING_REVIEW)
                        .build();
        when(placeRepository.findPlaceByGooglePlaceId("ChIJ-pending"))
                .thenReturn(Optional.of(pending));

        assertThrows(PlaceMissingException.class, () -> service.getPlaceDetails("ChIJ-pending"));

        verify(googlePlacesPort, never()).getPlaceDetails(anyString());
    }

    @Test
    @DisplayName("Must to return published survivor when absorbed id is requested")
    void mustToReturnPublishedSurvivorWhenAbsorbedIdIsRequested() {
        Place absorbed = published(5L, "ChIJ-absorbed", "Old").toBuilder().mergedIntoId(6L).build();
        Place survivor = published(6L, "ChIJ-survivor", "Survivor");
        when(placeRepository.findPlaceByGooglePlaceId("ChIJ-absorbed"))
                .thenReturn(Optional.of(absorbed));
        when(placeRepository.findPlaceById(6L)).thenReturn(Optional.of(survivor));
        when(placeRepository.findAllPlacePhotoById(6L)).thenReturn(Optional.empty());

        PlaceDetails details = service.getPlaceDetails("ChIJ-absorbed");

        assertEquals(6L, details.getId());
        assertEquals("Survivor", details.getName());
        verify(googlePlacesPort, never()).getPlaceDetails(anyString());
    }

    @Test
    @DisplayName("Don't should call Google when merge chain has no published survivor")
    void dontShouldCallGoogleWhenMergeChainHasNoPublishedSurvivor() {
        Place absorbed = published(5L, "ChIJ-broken", "Old").toBuilder().mergedIntoId(77L).build();
        when(placeRepository.findPlaceByGooglePlaceId("ChIJ-broken"))
                .thenReturn(Optional.of(absorbed));
        when(placeRepository.findPlaceById(77L)).thenReturn(Optional.empty());

        assertThrows(PlaceMissingException.class, () -> service.getPlaceDetails("ChIJ-broken"));

        verify(googlePlacesPort, never()).getPlaceDetails(anyString());
    }

    @Test
    @DisplayName("Must to return details for published closed place and zero coordinates")
    void mustToReturnDetailsForPublishedClosedPlaceAndZeroCoordinates() {
        Place closed =
                published(9L, "ChIJ-closed", "Closed").toBuilder()
                        .permanentlyClosed(true)
                        .latitude(0d)
                        .longitude(0d)
                        .build();
        when(placeRepository.findPlaceByGooglePlaceId("ChIJ-closed"))
                .thenReturn(Optional.of(closed));
        when(placeRepository.findAllPlacePhotoById(9L)).thenReturn(Optional.empty());

        PlaceDetails details = service.getPlaceDetails("ChIJ-closed");

        assertEquals("Closed", details.getName());
        verify(googlePlacesPort, never()).getPlaceDetails(anyString());
    }

    @Test
    @DisplayName("Must to call Google when local miss is not numeric")
    void mustToCallGoogleWhenLocalMissIsNotNumeric() {
        when(placeRepository.findPlaceByGooglePlaceId("ChIJ-google")).thenReturn(Optional.empty());
        when(placeSourceLinkRepository.findBySourceAndExternalId(PlaceSource.GOOGLE, "ChIJ-google"))
                .thenReturn(Optional.empty());
        PlaceDetails google =
                PlaceDetails.builder().googlePlaceId("ChIJ-google").name("Google Place").build();
        when(googlePlacesPort.getPlaceDetails("ChIJ-google")).thenReturn(google);

        PlaceDetails details = service.getPlaceDetails("ChIJ-google");

        assertEquals("Google Place", details.getName());
        verify(placeRepository, never()).savePlace(any());
    }

    @Test
    @DisplayName("Don't should map Google not found on local miss to PlaceMissingException")
    void dontShouldMapGoogleNotFoundOnLocalMissToPlaceMissingException() {
        stubExternalMiss("ChIJ-missing");
        when(googlePlacesPort.getPlaceDetails("ChIJ-missing"))
                .thenThrow(new PlaceDetailsNotFoundApiClientException());

        assertThrows(PlaceMissingException.class, () -> service.getPlaceDetails("ChIJ-missing"));
    }

    @Test
    @DisplayName("Don't should map Google zero results on local miss to PlaceMissingException")
    void dontShouldMapGoogleZeroResultsOnLocalMissToPlaceMissingException() {
        stubExternalMiss("ChIJ-zero");
        when(googlePlacesPort.getPlaceDetails("ChIJ-zero"))
                .thenThrow(new PlaceDetailsZeroResultsApiClientException());

        assertThrows(PlaceMissingException.class, () -> service.getPlaceDetails("ChIJ-zero"));
    }

    @Test
    @DisplayName("Don't should map Google invalid request on local miss to PlaceMissingException")
    void dontShouldMapGoogleInvalidRequestOnLocalMissToPlaceMissingException() {
        stubExternalMiss("ChIJ-invalid");
        when(googlePlacesPort.getPlaceDetails("ChIJ-invalid"))
                .thenThrow(new PlaceDetailsInvalidRequestApiClientException());

        assertThrows(PlaceMissingException.class, () -> service.getPlaceDetails("ChIJ-invalid"));
    }

    @Test
    @DisplayName("Don't should keep Google over query limit on local miss")
    void dontShouldKeepGoogleOverQueryLimitOnLocalMiss() {
        stubExternalMiss("ChIJ-quota");
        when(googlePlacesPort.getPlaceDetails("ChIJ-quota"))
                .thenThrow(new OverQueryLimitApiClientException());

        assertThrows(
                OverQueryLimitApiClientException.class,
                () -> service.getPlaceDetails("ChIJ-quota"));
    }

    @Test
    @DisplayName("Don't should keep Google request denied on local miss")
    void dontShouldKeepGoogleRequestDeniedOnLocalMiss() {
        stubExternalMiss("ChIJ-denied");
        when(googlePlacesPort.getPlaceDetails("ChIJ-denied"))
                .thenThrow(new RequestDeniedApiClientException());

        assertThrows(
                RequestDeniedApiClientException.class,
                () -> service.getPlaceDetails("ChIJ-denied"));
    }

    @Test
    @DisplayName("Don't should keep Google unexpected error on local miss")
    void dontShouldKeepGoogleUnexpectedErrorOnLocalMiss() {
        stubExternalMiss("ChIJ-error");
        when(googlePlacesPort.getPlaceDetails("ChIJ-error"))
                .thenThrow(new PlacesApiClientException("Unexpected Error"));

        assertThrows(PlacesApiClientException.class, () -> service.getPlaceDetails("ChIJ-error"));
    }

    @Test
    @DisplayName("Must to return stored gallery photos on local hit")
    void mustToReturnStoredGalleryPhotosOnLocalHit() {
        Place place = published(3L, "ChIJ-photo", "Photo Cafe");
        PlacePhoto photo = PlacePhoto.builder().photoReference("ref-1").build();
        when(placeRepository.findPlaceByGooglePlaceId("ChIJ-photo")).thenReturn(Optional.of(place));
        when(placeRepository.findAllPlacePhotoById(3L)).thenReturn(Optional.of(List.of(photo)));

        PlaceDetails details = service.getPlaceDetails("ChIJ-photo");

        assertNotNull(details.getPhotos());
        assertEquals(1, details.getPhotos().size());
        verify(googlePlacesPort, never()).getPlaceDetails(anyString());
        verify(placeRepository, never()).savePlacePhoto(anyLong(), any());
    }

    private void stubExternalMiss(String googlePlaceId) {
        when(placeRepository.findPlaceByGooglePlaceId(googlePlaceId)).thenReturn(Optional.empty());
        when(placeSourceLinkRepository.findBySourceAndExternalId(PlaceSource.GOOGLE, googlePlaceId))
                .thenReturn(Optional.empty());
    }

    private static Place published(Long id, String googlePlaceId, String name) {
        return Place.builder()
                .id(id)
                .googlePlaceId(googlePlaceId)
                .name(name)
                .about("")
                .contact("")
                .address("Rua")
                .latitude(-29.37)
                .longitude(-50.87)
                .visibility(PlaceVisibility.PUBLISHED)
                .permanentlyClosed(false)
                .build();
    }
}
