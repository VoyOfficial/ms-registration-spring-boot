package br.voy.domain.exception;

public class InvalidCredentialsException extends RuntimeException {

    public static final String MESSAGE_KEY = "error.auth.invalid.credentials";

    public InvalidCredentialsException() {
        super(MESSAGE_KEY);
    }
}
