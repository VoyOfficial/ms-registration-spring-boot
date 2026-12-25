package br.voy.domain.exception;

public class TooManyLoginAttemptsException extends RuntimeException {

    public static final String MESSAGE_KEY = "error.auth.too.many.attempts";

    private final long retryAfterSeconds;

    public TooManyLoginAttemptsException(long retryAfterSeconds) {
        super(MESSAGE_KEY);
        this.retryAfterSeconds = Math.max(1L, retryAfterSeconds);
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
