package br.voy.domain.exception;

public class JobRunMissingException extends RuntimeException {

    public static final String MESSAGE_KEY = "job.run.missing";

    public JobRunMissingException() {
        super(MESSAGE_KEY);
    }
}
