package br.voy.domain.exception;

public class DedupAlreadyResolvedException extends RuntimeException {

    public static final String MESSAGE_KEY = "dedup.already.resolved";

    public DedupAlreadyResolvedException() {
        super(MESSAGE_KEY);
    }
}
