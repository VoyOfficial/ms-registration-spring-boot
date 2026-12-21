package br.voy.domain.exception;

public class CuratorPlaceSourceInvalidException extends RuntimeException {

    public static final String MESSAGE_KEY = "curator.place.source.invalid";

    public CuratorPlaceSourceInvalidException() {
        super(MESSAGE_KEY);
    }
}
