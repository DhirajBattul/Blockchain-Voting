package com.dhiraj.blockchain_voting.exception;

public class ElectionNotFoundException extends RuntimeException {
	public ElectionNotFoundException(String message) {
		super(message);
	}

}
