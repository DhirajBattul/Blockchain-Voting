package com.dhiraj.blockchain_voting.exception;

public class AuthenticatedVoterNotFoundException extends RuntimeException {

    public AuthenticatedVoterNotFoundException() {
        super("Authenticated voter not found");
    }

    public AuthenticatedVoterNotFoundException(String message) {
        super(message);
    }
}