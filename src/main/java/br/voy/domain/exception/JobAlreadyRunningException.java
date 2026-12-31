package br.voy.domain.exception;

public class JobAlreadyRunningException extends RuntimeException {

    public static final String MESSAGE_KEY = "job.already.running";

    public JobAlreadyRunningException() {
        super(MESSAGE_KEY);
    }
}
