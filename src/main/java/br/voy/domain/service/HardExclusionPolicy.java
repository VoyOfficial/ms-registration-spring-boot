package br.voy.domain.service;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceVisibility;
import org.springframework.stereotype.Component;

@Component
public class HardExclusionPolicy {

    public boolean isExcluded(Place place) {
        if (place == null) {
            return true;
        }
        if (place.getVisibility() == PlaceVisibility.PENDING_REVIEW) {
            return true;
        }
        if (place.getMergedIntoId() != null) {
            return true;
        }
        if (place.isPermanentlyClosed()) {
            return true;
        }
        return !hasValidCoordinates(place);
    }

    public boolean hasValidCoordinates(Place place) {
        double latitude = place.getLatitude();
        double longitude = place.getLongitude();
        if (Double.isNaN(latitude) || Double.isNaN(longitude)) {
            return false;
        }
        if (latitude == 0d && longitude == 0d) {
            return false;
        }
        return latitude >= -90d && latitude <= 90d && longitude >= -180d && longitude <= 180d;
    }
}
