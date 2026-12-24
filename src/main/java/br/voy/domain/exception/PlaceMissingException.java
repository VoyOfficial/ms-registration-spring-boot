package br.voy.domain.exception;

public class PlaceMissingException extends RuntimeException {

    public static final String MESSAGE_KEY = "place.missing";

    public PlaceMissingException() {
        super(MESSAGE_KEY);
    }
}
