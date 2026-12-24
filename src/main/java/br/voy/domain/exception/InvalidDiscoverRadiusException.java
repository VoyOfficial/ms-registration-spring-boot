package br.voy.domain.exception;

public class InvalidDiscoverRadiusException extends RuntimeException {

    public static final String MESSAGE_KEY = "error.places.discover.radius.invalid";

    public InvalidDiscoverRadiusException() {
        super(MESSAGE_KEY);
    }
}
