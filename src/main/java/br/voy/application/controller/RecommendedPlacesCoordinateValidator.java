package br.voy.application.controller;

import br.voy.domain.exception.InvalidRecommendationCoordinateException;

public class RecommendedPlacesCoordinateValidator {

    public void validate(Double latitude, Double longitude) {
        if (!isValidLatitude(latitude)) {
            throw new InvalidRecommendationCoordinateException(
                    InvalidRecommendationCoordinateException.LATITUDE_MESSAGE_KEY);
        }
        if (!isValidLongitude(longitude)) {
            throw new InvalidRecommendationCoordinateException(
                    InvalidRecommendationCoordinateException.LONGITUDE_MESSAGE_KEY);
        }
    }

    private boolean isValidLatitude(Double latitude) {
        return latitude != null
                && !latitude.isNaN()
                && !latitude.isInfinite()
                && latitude >= -90d
                && latitude <= 90d;
    }

    private boolean isValidLongitude(Double longitude) {
        return longitude != null
                && !longitude.isNaN()
                && !longitude.isInfinite()
                && longitude >= -180d
                && longitude <= 180d;
    }
}
