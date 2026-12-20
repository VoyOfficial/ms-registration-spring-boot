package br.voy.domain.exception;

public class UnauthenticatedException extends RuntimeException {

    public static final String MESSAGE_KEY = "error.auth.unauthenticated";

    public UnauthenticatedException() {
        super(MESSAGE_KEY);
    }
}
