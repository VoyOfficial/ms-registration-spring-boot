package br.voy.domain.exception;

public class PlacePersistenceConflictException extends RuntimeException {

    public PlacePersistenceConflictException() {
        super("Place persistence conflict");
    }
}
