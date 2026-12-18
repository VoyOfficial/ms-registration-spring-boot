package br.voy.domain.exception;

public class EmailAlreadyExistsException extends RuntimeException {

    public static final String MESSAGE_KEY = "error.auth.email.already.exists";

    public EmailAlreadyExistsException() {
        super(MESSAGE_KEY);
    }
}
