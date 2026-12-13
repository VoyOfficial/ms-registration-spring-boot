package br.voy.domain.exception;

public class CuratorPlaceDuplicateException extends RuntimeException {

    public static final String MESSAGE_KEY = "curator.place.duplicate";

    public CuratorPlaceDuplicateException() {
        super(MESSAGE_KEY);
    }
}
