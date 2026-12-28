package com.loanworkflow.auth;

/** Somebody already has the username a new account asked for. */
public class UsernameTakenException extends RuntimeException {

    public UsernameTakenException() {
        super("This username is already taken.");
    }
}
