package br.voy.domain.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.maps.model.Geometry;
import com.google.maps.model.LatLng;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PlaceDetailsMappingTest {

    @Test
    @DisplayName(
            "Missing Google status stays unknown, OPERATIONAL opens, CLOSED_PERMANENTLY closes")
    void closedStatusFollowsExplicitGoogleStatus() {
        assertNull(PlaceDetails.toPlaceDetailsByGoogle(details(null, false)).closedStatus());
        assertEquals(
                Boolean.FALSE,
                PlaceDetails.toPlaceDetailsByGoogle(details("OPERATIONAL", false))
                        .getPermanentlyClosed());
        assertFalse(
                PlaceDetails.toPlaceDetailsByGoogle(details("OPERATIONAL", false))
                        .isPermanentlyClosed());
        assertTrue(
                PlaceDetails.toPlaceDetailsByGoogle(details("CLOSED_PERMANENTLY", false))
                        .isPermanentlyClosed());
        assertTrue(PlaceDetails.toPlaceDetailsByGoogle(details(null, true)).isPermanentlyClosed());
    }

    private static com.google.maps.model.PlaceDetails details(
            String businessStatus, boolean permanentlyClosed) {
        com.google.maps.model.PlaceDetails details = new com.google.maps.model.PlaceDetails();
        details.placeId = "google-id";
        details.name = "Cafe";
        details.geometry = new Geometry();
        details.geometry.location = new LatLng(-29.37, -50.87);
        details.businessStatus = businessStatus;
        details.permanentlyClosed = permanentlyClosed;
        return details;
    }
}
