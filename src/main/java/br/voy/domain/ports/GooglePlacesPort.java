package br.voy.domain.ports;

import br.voy.domain.entity.Coordinates;
import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.PlaceDetails;

public interface GooglePlacesPort {

    NearbyPlaces getNearbyPlaces(
            Coordinates coordinates, Integer radius, String placeType, String nextPageToken);

    default NearbyPlaces getNearbyPlacesWithoutPhotos(
            Coordinates coordinates, Integer radius, String placeType, String nextPageToken) {
        return getNearbyPlaces(coordinates, radius, placeType, nextPageToken);
    }

    PlaceDetails getPlaceDetails(String placeId);

    default PlaceDetails getPlaceDetailsWithoutPhotos(String placeId) {
        return getPlaceDetails(placeId);
    }

    PlaceDetails getPlaceFromText(String placeName, String city);

    NearbyPlaces textSearch(
            String query,
            Coordinates coordinates,
            Integer radiusMeters,
            String placeType,
            String nextPageToken);

    default NearbyPlaces textSearchWithoutPhotos(
            String query,
            Coordinates coordinates,
            Integer radiusMeters,
            String placeType,
            String nextPageToken) {
        return textSearch(query, coordinates, radiusMeters, placeType, nextPageToken);
    }

    default br.voy.domain.entity.PlacePhoto fetchListPhoto(String photoReference) {
        return null;
    }
}
