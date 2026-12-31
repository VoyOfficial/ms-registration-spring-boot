package br.voy.infrastructure.agents.mocks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import br.voy.domain.entity.Coordinates;
import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.PlacePhoto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class GooglePlacesAdapterMockTest {

    private final GooglePlacesAdapterMock mock = new GooglePlacesAdapterMock();

    @Test
    @DisplayName("The mock nearby fallback returns places without waiting on photo download")
    void nearbyWithoutPhotosReturnsMockPlaces() {
        NearbyPlaces nearby =
                mock.getNearbyPlacesWithoutPhotos(
                        new Coordinates(-29.37, -50.87), 10000, null, null);

        assertFalse(nearby.getPlaces().isEmpty());
        assertEquals("Restaurante Fictício", nearby.getPlaces().get(0).getName());
    }

    @Test
    @DisplayName("The mock list photo returns a stored banner for a reference")
    void fetchListPhotoReturnsMockBanner() {
        PlacePhoto photo = mock.fetchListPhoto("photo_reference_1");

        assertEquals("photo_reference_1", photo.getPhotoReference());
        assertEquals("bW9jaw==", photo.getImageBase64());
        assertNull(mock.fetchListPhoto(" "));
    }

    @Test
    @DisplayName("The mock text search without photos returns places without a downloaded banner")
    void textSearchWithoutPhotosReturnsMockPlaces() {
        NearbyPlaces nearby =
                mock.textSearchWithoutPhotos(
                        "Pizza", new Coordinates(-29.37, -50.87), 5000, null, null);

        assertFalse(nearby.getPlaces().isEmpty());
        assertEquals("Pizza", nearby.getPlaces().get(0).getName());
        assertNull(nearby.getPlaces().get(0).principalPhotoBase64());
    }
}
