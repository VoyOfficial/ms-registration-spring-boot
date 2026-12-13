package br.voy.domain.exception;

public class DedupDecisionInvalidException extends RuntimeException {

    public static final String MESSAGE_KEY = "dedup.decision.invalid";

    public DedupDecisionInvalidException() {
        super(MESSAGE_KEY);
    }
}
