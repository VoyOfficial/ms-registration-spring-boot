package br.voy.domain.exception;

public class InvalidPaginationTokenException extends RuntimeException {

    public static final String MESSAGE_KEY = "error.places.pagination.token.invalid";

    private final String reason;

    public InvalidPaginationTokenException(String reason) {
        super(MESSAGE_KEY);
        this.reason = reason;
    }

    public String getReason() {
        return reason;
    }
}
