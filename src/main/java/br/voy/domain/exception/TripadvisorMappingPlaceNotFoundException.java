package br.voy.domain.exception;

public class TripadvisorMappingPlaceNotFoundException extends RuntimeException {

    public static final String MESSAGE_KEY = "tripadvisor.mapping.place.not.found";

    public TripadvisorMappingPlaceNotFoundException() {
        super(MESSAGE_KEY);
    }
}
