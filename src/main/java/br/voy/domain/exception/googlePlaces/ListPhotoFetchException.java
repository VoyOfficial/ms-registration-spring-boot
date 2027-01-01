package br.voy.domain.exception.googlePlaces;

public class ListPhotoFetchException extends RuntimeException {

    private static final String defaultMessage = "error.places.api.default.message";

    public ListPhotoFetchException(Throwable cause) {
        super(defaultMessage, cause);
    }

    public ListPhotoFetchException() {
        super(defaultMessage);
    }
}
