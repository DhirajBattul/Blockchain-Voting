package com.dhiraj.blockchain_voting.exception;

public class ElectionNotActiveException extends RuntimeException {
	public ElectionNotActiveException(String message) {
		super(message);
	}

}
