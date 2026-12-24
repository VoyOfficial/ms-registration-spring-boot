package br.voy.domain.exception;

public class TooManySignupAttemptsException extends RuntimeException {

    public static final String MESSAGE_KEY = "error.auth.signup.too.many.attempts";

    private final long retryAfterSeconds;

    public TooManySignupAttemptsException(long retryAfterSeconds) {
        super(MESSAGE_KEY);
        this.retryAfterSeconds = Math.max(1L, retryAfterSeconds);
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
