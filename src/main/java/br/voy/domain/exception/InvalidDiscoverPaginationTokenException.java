package br.voy.domain.exception;

public class InvalidDiscoverPaginationTokenException extends RuntimeException {

    public static final String MESSAGE_KEY = "error.places.pagination.token.invalid";

    public InvalidDiscoverPaginationTokenException(String reason) {
        super(reason);
    }
}
