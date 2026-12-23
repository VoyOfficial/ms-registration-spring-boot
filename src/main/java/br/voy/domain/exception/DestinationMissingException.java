package br.voy.domain.exception;

public class DestinationMissingException extends RuntimeException {

    public static final String MESSAGE_KEY = "destination.missing";

    public DestinationMissingException() {
        super(MESSAGE_KEY);
    }
}
