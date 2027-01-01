package br.voy.infrastructure.agents.adapters;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.voy.domain.entity.Coordinates;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlacePhoto;
import br.voy.infrastructure.agents.PlacesApiClient;
import com.google.maps.model.Geometry;
import com.google.maps.model.LatLng;
import com.google.maps.model.Photo;
import com.google.maps.model.PlaceType;
import com.google.maps.model.PlacesSearchResponse;
import com.google.maps.model.PlacesSearchResult;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GooglePlacesAdapterTest {

    @Mock private PlacesApiClient placesApiClient;

    @InjectMocks private GooglePlacesAdapter adapter;

    @Test
    @DisplayName("Should expose the downloaded Google photo as banner base64")
    void shouldExposeDownloadedGooglePhotoAsBannerBase64() {
        PlacesSearchResult result = searchResult("google-place", "Google Museum", "google-ref");
        PlacesSearchResponse response = responseOf(result);

        when(placesApiClient.searchForNearbyPlaces(any(), any(), any(), any()))
                .thenReturn(response);
        when(placesApiClient.getPlacePhotos(any(), anyInt()))
                .thenReturn(
                        List.of(
                                PlacePhoto.builder()
                                        .photoReference("google-ref")
                                        .imageBase64("R29vZ2xlQmFubmVy")
                                        .build()));

        var nearby = adapter.getNearbyPlaces(new Coordinates(-29.38, -50.87), 5000, "", null);
        Place place = nearby.getPlaces().get(0);

        assertEquals("google-ref", place.getPrincipalPhoto());
        assertEquals("R29vZ2xlQmFubmVy", place.getPhotos().get(0).getImageBase64());
    }

    @Test
    @DisplayName("Should download only the first photo for a list result")
    void shouldDownloadOnlyTheFirstPhotoForAListResult() {
        Photo first = new Photo();
        first.photoReference = "first-ref";
        Photo second = new Photo();
        second.photoReference = "second-ref";

        PlacesSearchResult result = new PlacesSearchResult();
        result.placeId = "google-place";
        result.name = "Pizza Place";
        result.geometry = new Geometry();
        result.geometry.location = new LatLng(-29.38, -50.87);
        result.photos = new Photo[] {first, second};

        PlacesSearchResponse response = new PlacesSearchResponse();
        response.results = new PlacesSearchResult[] {result};

        when(placesApiClient.textSearchQuery(
                        any(), any(), any(), nullable(PlaceType.class), nullable(String.class)))
                .thenReturn(response);
        when(placesApiClient.getPlacePhotos(any(), anyInt())).thenReturn(List.of());

        adapter.textSearch("Pizza", new Coordinates(-29.38, -50.87), 5000, null, null);

        verify(placesApiClient)
                .getPlacePhotos(
                        argThat(
                                photos ->
                                        photos.length == 1
                                                && "first-ref".equals(photos[0].photoReference)),
                        eq(PlacesApiClient.LIST_PHOTO_MAX_WIDTH));
    }

    @Test
    @DisplayName("Unknown OSM-style types do not throw and nearby search still runs")
    void unknownPlaceTypeDoesNotThrow() {
        PlacesSearchResponse response = new PlacesSearchResponse();
        response.results = new PlacesSearchResult[] {};
        when(placesApiClient.searchForNearbyPlacesForFallback(
                        any(), any(), nullable(PlaceType.class), any()))
                .thenReturn(response);

        adapter.getNearbyPlacesWithoutPhotos(
                new Coordinates(-29.38, -50.87), 5000, "viewpoint", null);
        adapter.getNearbyPlacesWithoutPhotos(
                new Coordinates(-29.38, -50.87), 5000, "theme_park", null);

        verify(placesApiClient, org.mockito.Mockito.times(2))
                .searchForNearbyPlacesForFallback(any(), any(), nullable(PlaceType.class), any());
    }

    @Test
    @DisplayName("Nearby search without photos does not wait on a slow photo download")
    void nearbyWithoutPhotosSkipsSlowPhotoFetch() {
        Photo photo = new Photo();
        photo.photoReference = "slow-ref";
        PlacesSearchResult result = new PlacesSearchResult();
        result.placeId = "google-place";
        result.name = "Slow Photo";
        result.geometry = new Geometry();
        result.geometry.location = new LatLng(-29.38, -50.87);
        result.photos = new Photo[] {photo};
        PlacesSearchResponse response = new PlacesSearchResponse();
        response.results = new PlacesSearchResult[] {result};
        when(placesApiClient.searchForNearbyPlacesForFallback(any(), any(), any(), any()))
                .thenReturn(response);

        long started = System.currentTimeMillis();
        var nearby =
                adapter.getNearbyPlacesWithoutPhotos(
                        new Coordinates(-29.38, -50.87), 5000, "", null);
        assertEquals(1, nearby.getPlaces().size());
        org.junit.jupiter.api.Assertions.assertTrue(System.currentTimeMillis() - started < 1000);
        verify(placesApiClient, org.mockito.Mockito.never()).getPlacePhotos(any(), anyInt());
    }

    @Test
    @DisplayName("CLOSED_PERMANENTLY maps onto permanentlyClosed")
    void closedPermanentlyIsMapped() {
        PlacesSearchResult result = searchResult("closed-place", "Closed", null);
        result.businessStatus = "CLOSED_PERMANENTLY";
        PlacesSearchResponse response = responseOf(result);
        when(placesApiClient.searchForNearbyPlacesForFallback(any(), any(), any(), any()))
                .thenReturn(response);

        var nearby =
                adapter.getNearbyPlacesWithoutPhotos(
                        new Coordinates(-29.38, -50.87), 5000, "", null);
        org.junit.jupiter.api.Assertions.assertTrue(
                nearby.getPlaces().get(0).isPermanentlyClosed());
    }

    @Test
    @DisplayName("Photo enrichment keeps permanentlyClosed")
    void photoEnrichmentKeepsClosedFlag() {
        PlacesSearchResult result = searchResult("closed-photo", "Closed Photo", "closed-ref");
        result.businessStatus = "CLOSED_PERMANENTLY";
        PlacesSearchResponse response = responseOf(result);
        when(placesApiClient.searchForNearbyPlaces(any(), any(), any(), any()))
                .thenReturn(response);
        when(placesApiClient.getPlacePhotos(any(), anyInt()))
                .thenReturn(
                        List.of(
                                PlacePhoto.builder()
                                        .photoReference("closed-ref")
                                        .imageBase64("Y2xvc2Vk")
                                        .build()));

        var nearby = adapter.getNearbyPlaces(new Coordinates(-29.38, -50.87), 5000, "", null);
        org.junit.jupiter.api.Assertions.assertTrue(
                nearby.getPlaces().get(0).isPermanentlyClosed());
        assertEquals("Y2xvc2Vk", nearby.getPlaces().get(0).getPhotos().get(0).getImageBase64());
    }

    @Test
    @DisplayName(
            "Details without photos expose the first photo reference and skip gallery download")
    void detailsWithoutPhotosExposeReference() {
        com.google.maps.model.PlaceDetails details = new com.google.maps.model.PlaceDetails();
        details.placeId = "google-place";
        details.name = "Museum";
        details.geometry = new Geometry();
        details.geometry.location = new LatLng(-29.38, -50.87);
        Photo photo = new Photo();
        photo.photoReference = "details-ref";
        details.photos = new Photo[] {photo};
        when(placesApiClient.getPlaceDetails("google-place")).thenReturn(details);

        var mapped = adapter.getPlaceDetailsWithoutPhotos("google-place");

        assertEquals("details-ref", mapped.getPrincipalPhotoReference());
        verify(placesApiClient, org.mockito.Mockito.never()).getPlacePhotos(any(), anyInt());
        verify(placesApiClient, org.mockito.Mockito.never()).getPlacePhotos(any());
    }

    @Test
    @DisplayName("List photo download failure is propagated instead of returning null")
    void fetchListPhotoPropagatesClientFailure() {
        when(placesApiClient.fetchListPhoto("slow-ref"))
                .thenThrow(new br.voy.domain.exception.googlePlaces.ListPhotoFetchException());
        org.junit.jupiter.api.Assertions.assertThrows(
                br.voy.domain.exception.googlePlaces.ListPhotoFetchException.class,
                () -> adapter.fetchListPhoto("slow-ref"));
    }

    @Test
    @DisplayName("List photo success without bytes returns the empty payload")
    void fetchListPhotoReturnsEmptyBytesOnConfirmedMiss() {
        when(placesApiClient.fetchListPhoto("empty-ref"))
                .thenReturn(
                        PlacePhoto.builder().photoReference("empty-ref").imageBase64("").build());
        PlacePhoto photo = adapter.fetchListPhoto("empty-ref");
        assertEquals("empty-ref", photo.getPhotoReference());
        org.junit.jupiter.api.Assertions.assertTrue(
                photo.getImageBase64() == null || photo.getImageBase64().isBlank());
    }

    private static PlacesSearchResult searchResult(String placeId, String name, String photoRef) {
        PlacesSearchResult result = new PlacesSearchResult();
        result.placeId = placeId;
        result.name = name;
        result.geometry = new Geometry();
        result.geometry.location = new LatLng(-29.38, -50.87);
        if (photoRef != null) {
            Photo photo = new Photo();
            photo.photoReference = photoRef;
            result.photos = new Photo[] {photo};
        }
        return result;
    }

    private static PlacesSearchResponse responseOf(PlacesSearchResult result) {
        PlacesSearchResponse response = new PlacesSearchResponse();
        response.results = new PlacesSearchResult[] {result};
        return response;
    }
}
