package br.voy.domain.exception;

public class DiscoverSnapshotUnavailableException extends RuntimeException {

    public static final String MESSAGE_KEY = "error.places.discover.snapshot.unavailable";

    public DiscoverSnapshotUnavailableException() {
        super(MESSAGE_KEY);
    }
}
