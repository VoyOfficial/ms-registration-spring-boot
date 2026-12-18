package br.voy.domain.exception;

public class ForbiddenException extends RuntimeException {

    public static final String MESSAGE_KEY = "error.auth.forbidden";

    public ForbiddenException() {
        super(MESSAGE_KEY);
    }
}
