package br.voy.infrastructure.agents.mocks;

import br.voy.domain.entity.Coordinates;
import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.ports.GooglePlacesPort;
import com.google.maps.model.AddressComponent;
import com.google.maps.model.AddressType;
import com.google.maps.model.Geometry;
import com.google.maps.model.LatLng;
import com.google.maps.model.OpeningHours;
import com.google.maps.model.Photo;
import com.google.maps.model.PlaceEditorialSummary;
import com.google.maps.model.PlacesSearchResponse;
import com.google.maps.model.PlacesSearchResult;
import com.google.maps.model.PlusCode;
import com.google.maps.model.PriceLevel;
import java.util.Arrays;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "voy.services.mock.enable", havingValue = "true")
public class GooglePlacesAdapterMock implements GooglePlacesPort {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    public NearbyPlaces getNearbyPlaces(
            Coordinates coordinates, Integer radius, String placeType, String nextPageToken) {

        logger.info(
                "GOOGLE PLACES API ADAPTER MOCK - STARTING NEARBY SEARCH MOCKED - Coordinates: {}, Radius: {}, PlaceType: {}",
                coordinates,
                radius,
                placeType);

        PlacesSearchResponse placesSearchResponse = new PlacesSearchResponse();

        PlacesSearchResult result1 = new PlacesSearchResult();
        result1.name = "Restaurante Fictício";
        result1.formattedAddress = "123 Rua Fictícia, Cidade Fictícia";
        result1.placeId = "place_id_123";
        result1.types = new String[] {"restaurant"};
        result1.rating = 5.0f;
        result1.userRatingsTotal = 5;
        result1.geometry = new Geometry();
        result1.geometry.location = new LatLng(37.12345, -122.67890);

        Photo photo1 = new Photo();
        photo1.photoReference = "photo_reference_1";

        result1.photos = new Photo[] {photo1};

        PlacesSearchResult result2 = new PlacesSearchResult();
        result2.name = "Hotel Fictício";
        result2.formattedAddress = "456 Avenida Fictícia, Cidade Fictícia";
        result2.placeId = "place_id_456";
        result2.types = new String[] {"lodging"};
        result2.rating = 3.0f;
        result2.userRatingsTotal = 10;
        result2.geometry = new Geometry();
        result2.geometry.location = new LatLng(37.54321, -122.98765);

        Photo photo2 = new Photo();
        photo2.photoReference = "photo_reference_2";
        result2.photos = new Photo[] {photo2};

        PlacesSearchResult result3 = new PlacesSearchResult();
        result3.name = "Parque Fictício";
        result3.formattedAddress = "789 Praça Fictícia, Cidade Fictícia";
        result3.placeId = "place_id_789";
        result3.types = new String[] {"park"};
        result3.rating = 4.5f;
        result3.userRatingsTotal = 50;
        result3.geometry = new Geometry();
        result3.geometry.location = new LatLng(37.98765, -122.12345);

        Photo photo3 = new Photo();
        photo3.photoReference = "photo_reference_3";
        result3.photos = new Photo[] {photo3};

        PlacesSearchResult result4 = new PlacesSearchResult();
        result4.name = "Museu Fictício";
        result4.formattedAddress = "101 Museu Fictício, Cidade Fictícia";
        result4.placeId = "place_id_101";
        result4.types = new String[] {"museum"};
        result4.rating = 4.8f;
        result4.userRatingsTotal = 100;
        result4.geometry = new Geometry();
        result4.geometry.location = new LatLng(37.65432, -122.23456);

        Photo photo4 = new Photo();
        photo4.photoReference = "photo_reference_4";
        result4.photos = new Photo[] {photo4};

        placesSearchResponse.results =
                new PlacesSearchResult[] {result1, result2, result3, result4};
        placesSearchResponse.nextPageToken = "3ee92b07-1305-4d1c-b5bb-b9283e9b1337";

        var places =
                Arrays.stream(placesSearchResponse.results)
                        .map(Place::toNearbyPlace)
                        .collect(Collectors.toList());

        var nearbyPlaces = new NearbyPlaces(places, placesSearchResponse.nextPageToken);

        logger.info(
                "GOOGLE PLACES API ADAPTER MOCK - FINISH NEARBY SEARCH MOCKED - Nearby Places: {}",
                nearbyPlaces);

        return nearbyPlaces;
    }

    @Override
    public NearbyPlaces getNearbyPlacesWithoutPhotos(
            Coordinates coordinates, Integer radius, String placeType, String nextPageToken) {
        return getNearbyPlaces(coordinates, radius, placeType, nextPageToken);
    }

    @Override
    public br.voy.domain.entity.PlacePhoto fetchListPhoto(String photoReference) {
        if (photoReference == null || photoReference.isBlank()) {
            return null;
        }
        return br.voy.domain.entity.PlacePhoto.builder()
                .photoReference(photoReference)
                .imageBase64("bW9jaw==")
                .build();
    }

    @Override
    public br.voy.domain.entity.PlaceDetails getPlaceDetails(String placeId) {

        logger.info(
                "GOOGLE PLACES API ADAPTER MOCK - GET PLACE DETAILS MOCKED - Place Id: {}",
                placeId);

        com.google.maps.model.PlaceDetails details = new com.google.maps.model.PlaceDetails();

        details.addressComponents = new AddressComponent[] {new AddressComponent()};
        details.adrAddress = "Adr Address";
        details.businessStatus = "OPERATIONAL";
        details.curbsidePickup = true;
        details.currentOpeningHours = new OpeningHours();
        details.delivery = true;
        details.dineIn = true;
        details.editorialSummary = new PlaceEditorialSummary();
        details.formattedAddress = "Formatted Address";
        details.formattedPhoneNumber = "123-456-7890";
        details.geometry = new Geometry();
        details.geometry.location =
                new LatLng(-23.5505, -46.6333); // São Paulo coordinates as example
        details.internationalPhoneNumber = "+1 123-456-7890";
        details.name = "Random Place";
        details.openingHours = new OpeningHours();
        details.photos = new Photo[] {new Photo()};
        details.placeId = "random_place_id";
        details.plusCode = new PlusCode();
        details.priceLevel = PriceLevel.MODERATE;
        details.rating = 4.5f;
        details.reservable = true;
        details.reviews =
                new com.google.maps.model.PlaceDetails.Review[] {
                    new com.google.maps.model.PlaceDetails.Review()
                };
        details.secondaryOpeningHours = new OpeningHours();
        details.servesBeer = true;
        details.servesBreakfast = true;
        details.servesBrunch = true;
        details.servesDinner = true;
        details.servesLunch = true;
        details.servesVegetarianFood = true;
        details.servesWine = true;
        details.takeout = true;
        details.types =
                new AddressType[] {
                    AddressType.LODGING, AddressType.POINT_OF_INTEREST, AddressType.ESTABLISHMENT
                };
        details.userRatingsTotal = 100;
        details.utcOffset = -180;
        details.vicinity = "Random Vicinity";
        details.wheelchairAccessibleEntrance = true;
        details.htmlAttributions = new String[] {"attribution1", "attribution2"};

        logger.info(
                "GOOGLE PLACES API ADAPTER MOCK - FINISH GET PLACE DETAILS MOCKED - Place: {}",
                details.name);

        return br.voy.domain.entity.PlaceDetails.toPlaceDetailsByGoogle(details);
    }

    @Override
    public br.voy.domain.entity.PlaceDetails getPlaceFromText(String placeName, String city) {
        return null; // TODO implementar mock
    }

    @Override
    public NearbyPlaces textSearch(
            String query,
            Coordinates coordinates,
            Integer radiusMeters,
            String placeType,
            String nextPageToken) {

        logger.info(
                "GOOGLE PLACES API ADAPTER MOCK - STARTING TEXT SEARCH MOCKED - query: {}, Coordinates: {}, PlaceType: {}",
                query,
                coordinates,
                placeType);

        PlacesSearchResult result = new PlacesSearchResult();
        result.name = query != null && !query.isBlank() ? query : "Local Fictício Busca";
        result.formattedAddress = "100 Rua Busca, Cidade Fictícia";
        result.placeId = "text_search_place_id_001";
        result.types =
                new String[] {placeType != null && !placeType.isBlank() ? placeType : "restaurant"};
        result.rating = 4.2f;
        result.userRatingsTotal = 42;
        result.geometry = new Geometry();
        result.geometry.location =
                new LatLng(coordinates.getLatitude(), coordinates.getLongitude());

        Photo photo = new Photo();
        photo.photoReference = "text_search_photo_ref";
        result.photos = new Photo[] {photo};

        PlacesSearchResponse placesSearchResponse = new PlacesSearchResponse();
        placesSearchResponse.results = new PlacesSearchResult[] {result};
        placesSearchResponse.nextPageToken = null;

        var places =
                Arrays.stream(placesSearchResponse.results)
                        .map(Place::toNearbyPlace)
                        .collect(Collectors.toList());

        return new NearbyPlaces(places, placesSearchResponse.nextPageToken);
    }

    @Override
    public NearbyPlaces textSearchWithoutPhotos(
            String query,
            Coordinates coordinates,
            Integer radiusMeters,
            String placeType,
            String nextPageToken) {
        return textSearch(query, coordinates, radiusMeters, placeType, nextPageToken);
    }
}
