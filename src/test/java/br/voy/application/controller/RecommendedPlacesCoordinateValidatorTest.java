package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import br.voy.domain.exception.InvalidRecommendationCoordinateException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RecommendedPlacesCoordinateValidatorTest {

    private RecommendedPlacesCoordinateValidator validator;

    @BeforeEach
    void setUp() {
        validator = new RecommendedPlacesCoordinateValidator();
    }

    @Test
    @DisplayName("Should accept inclusive latitude and longitude bounds")
    void inclusiveBoundsAreAccepted() {
        assertDoesNotThrow(() -> validator.validate(-90d, -180d));
        assertDoesNotThrow(() -> validator.validate(90d, 180d));
        assertDoesNotThrow(() -> validator.validate(-90d, 180d));
        assertDoesNotThrow(() -> validator.validate(90d, -180d));
    }

    @Test
    @DisplayName("Should accept zero coordinates")
    void zeroCoordinatesAreAccepted() {
        assertDoesNotThrow(() -> validator.validate(0d, 0d));
    }

    @Test
    @DisplayName("Should reject latitude outside the inclusive range")
    void latitudeOutOfRangeIsRejected() {
        assertLatitudeRejected(123d, -50.8764d);
        assertLatitudeRejected(-90.0001d, -50.8764d);
        assertLatitudeRejected(90.0001d, -50.8764d);
    }

    @Test
    @DisplayName("Should reject longitude outside the inclusive range")
    void longitudeOutOfRangeIsRejected() {
        assertLongitudeRejected(-29.3746d, 181d);
        assertLongitudeRejected(-29.3746d, -181d);
        assertLongitudeRejected(-29.3746d, 180.0001d);
        assertLongitudeRejected(-29.3746d, -180.0001d);
    }

    @Test
    @DisplayName("Should report latitude first when both coordinates are out of range")
    void bothOutOfRangeReportsLatitudeFirst() {
        InvalidRecommendationCoordinateException exception =
                assertThrows(
                        InvalidRecommendationCoordinateException.class,
                        () -> validator.validate(123d, 181d));
        assertEquals(
                InvalidRecommendationCoordinateException.LATITUDE_MESSAGE_KEY,
                exception.getMessage());
    }

    @Test
    @DisplayName("Should reject NaN and infinities on both axes")
    void nanAndInfinityAreRejected() {
        assertLatitudeRejected(Double.NaN, -50.8764d);
        assertLatitudeRejected(Double.POSITIVE_INFINITY, -50.8764d);
        assertLatitudeRejected(Double.NEGATIVE_INFINITY, -50.8764d);
        assertLongitudeRejected(-29.3746d, Double.NaN);
        assertLongitudeRejected(-29.3746d, Double.POSITIVE_INFINITY);
        assertLongitudeRejected(-29.3746d, Double.NEGATIVE_INFINITY);
    }

    private void assertLatitudeRejected(Double latitude, Double longitude) {
        InvalidRecommendationCoordinateException exception =
                assertThrows(
                        InvalidRecommendationCoordinateException.class,
                        () -> validator.validate(latitude, longitude));
        assertEquals(
                InvalidRecommendationCoordinateException.LATITUDE_MESSAGE_KEY,
                exception.getMessage());
    }

    private void assertLongitudeRejected(Double latitude, Double longitude) {
        InvalidRecommendationCoordinateException exception =
                assertThrows(
                        InvalidRecommendationCoordinateException.class,
                        () -> validator.validate(latitude, longitude));
        assertEquals(
                InvalidRecommendationCoordinateException.LONGITUDE_MESSAGE_KEY,
                exception.getMessage());
    }
}
