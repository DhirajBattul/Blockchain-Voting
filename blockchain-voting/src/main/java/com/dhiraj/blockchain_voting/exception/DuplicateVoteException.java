package com.dhiraj.blockchain_voting.exception;

public class DuplicateVoteException extends RuntimeException {
	public DuplicateVoteException(String message) {
		super(message);
	}

}
