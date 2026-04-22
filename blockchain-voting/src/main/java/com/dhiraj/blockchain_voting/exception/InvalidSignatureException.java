package com.dhiraj.blockchain_voting.exception;

public class InvalidSignatureException extends RuntimeException {
	public InvalidSignatureException(String message) {
		super(message);
	}

}
