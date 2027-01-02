package br.voy.domain.exception;

public class JobUnknownException extends RuntimeException {

    public static final String MESSAGE_KEY = "job.unknown";

    public JobUnknownException() {
        super(MESSAGE_KEY);
    }
}
