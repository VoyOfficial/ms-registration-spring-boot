package br.voy.domain.exception;

public class PlacePersistenceConflictException extends RuntimeException {

    public static final String MESSAGE_KEY = "place.persistence.conflict";

    public PlacePersistenceConflictException() {
        super(MESSAGE_KEY);
    }
}
