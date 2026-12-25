package br.voy.domain.exception;

public class WeakPasswordException extends RuntimeException {

    public WeakPasswordException(String messageKey) {
        super(messageKey);
    }
}
