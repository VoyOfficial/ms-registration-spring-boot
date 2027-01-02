package br.voy.domain.exception;

public class InvalidRecommendationCoordinateException extends RuntimeException {

    public static final String LATITUDE_MESSAGE_KEY =
            "error.places.recommendation.latitude.out.of.range";

    public static final String LONGITUDE_MESSAGE_KEY =
            "error.places.recommendation.longitude.out.of.range";

    public InvalidRecommendationCoordinateException(String messageKey) {
        super(messageKey);
    }
}
