package br.voy.domain.exception;

public class CuratorUnauthenticatedException extends RuntimeException {

    public static final String MESSAGE_KEY = "curator.unauthenticated";

    public CuratorUnauthenticatedException() {
        super(MESSAGE_KEY);
    }
}
