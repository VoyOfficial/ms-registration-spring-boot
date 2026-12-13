package br.voy.domain.exception;

public class CuratorNotAuthorizedException extends RuntimeException {

    public static final String MESSAGE_KEY = "curator.not.authorized";

    public CuratorNotAuthorizedException() {
        super(MESSAGE_KEY);
    }
}
