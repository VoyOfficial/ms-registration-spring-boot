package br.voy.domain.exception;

public class DedupCandidateNotFoundException extends RuntimeException {

    public static final String MESSAGE_KEY = "dedup.candidate.not.found";

    public DedupCandidateNotFoundException() {
        super(MESSAGE_KEY);
    }
}
