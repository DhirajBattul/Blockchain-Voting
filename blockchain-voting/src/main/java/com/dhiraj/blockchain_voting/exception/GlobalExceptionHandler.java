package com.dhiraj.blockchain_voting.exception;

import com.dhiraj.blockchain_voting.dto.response.ApiResponse;
import lombok.extern.slf4j.Slf4j;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(DuplicateVoterException.class)
    public ResponseEntity<ApiResponse<Void>> handleDuplicateVoter(DuplicateVoterException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiResponse.error(ex.getMessage()));
    }

    @ExceptionHandler(DuplicateVoteException.class)
    public ResponseEntity<ApiResponse<Void>> handleDuplicateVote(DuplicateVoteException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiResponse.error(ex.getMessage()));
    }

    @ExceptionHandler(InvalidSignatureException.class)
    public ResponseEntity<ApiResponse<Void>> handleInvalidSignature(InvalidSignatureException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ApiResponse.error(ex.getMessage()));
    }

    @ExceptionHandler(ElectionNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleElectionNotFound(ElectionNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(ex.getMessage()));
    }

    @ExceptionHandler(ElectionNotActiveException.class)
    public ResponseEntity<ApiResponse<Void>> handleElectionNotActive(ElectionNotActiveException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ApiResponse.error(ex.getMessage()));
    }

    @ExceptionHandler(CandidateNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleCandidateNotFound(CandidateNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(ex.getMessage()));
    }

    @ExceptionHandler(ConsensusException.class)
    public ResponseEntity<ApiResponse<Void>> handleConsensus(ConsensusException ex) {
        log.error("Consensus failure: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiResponse.error("Consensus failure: " + ex.getMessage()));
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ApiResponse<Void>> handleBadCredentials(BadCredentialsException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiResponse.error("Invalid email or password"));
    }
    @ExceptionHandler(AuthenticatedVoterNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleAuthenticatedVoterNotFound(
            AuthenticatedVoterNotFoundException ex) {

        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiResponse.error(ex.getMessage()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ApiResponse.error("Access denied"));
    }

    /**
     * Handles business rule violations thrown as IllegalStateException.
     * Example: TallyService throws this when results are requested for
     * a non-CLOSED election — returns 409 Conflict with the message.
     */
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ApiResponse<Void>> handleIllegalState(IllegalStateException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiResponse.error(ex.getMessage()));
    }

    /**
     * Handles validation failures thrown as IllegalArgumentException.
     * Example: ElectionService throws this when endTime is before startTime.
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Void>> handleIllegalArgument(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ApiResponse.error(ex.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException ex) {
        String errors = ex.getBindingResult().getFieldErrors()
                .stream().map(FieldError::getDefaultMessage)
                .collect(Collectors.joining(", "));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ApiResponse.error(errors));
    }
    
    /**
     * Fix #2 (new): VoteSerializationException — thrown by VotingService.serializeVote()
     * when the vote JSON cannot be built for block sealing.
     *
     * This is an internal server error — the vote itself was valid but something
     * went wrong during serialization. Return 500 with a safe message (no internal
     * details exposed) and log the full cause for diagnosis.
     */
    
    @ExceptionHandler(VoteSerializationException.class)
    public ResponseEntity<ApiResponse<Void>> handleVoteSerialization(VoteSerializationException ex) {
        log.error("Vote serialization failed — block sealing aborted: {}", ex.getMessage(), ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.error(
                        "Vote was accepted but could not be sealed into a block. " +
                        "Please contact the election administrator."));
    }
    
    /**
     * Fix #3 (new): DataIntegrityViolationException fallthrough handler.
     *
     * VotingService.castVote() catches DataIntegrityViolationException specifically
     * for the uq_vote_voter_election constraint and converts it to DuplicateVoteException.
     * Any OTHER DataIntegrityViolationException (FK violation, NOT NULL, etc.) is
     * rethrown and falls through to here.
     *
     * Without this handler it would reach the generic Exception handler and return
     * 500 with "An unexpected error occurred" — correct status code but no useful
     * logging context distinguishing it from other unexpected errors.
     *
     * With this handler:
     *   - Logged at ERROR with full details for diagnosis
     *   - Returns 409 Conflict (the data violated a DB constraint)
     *   - Client gets a clear message that does NOT say "you already voted"
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleDataIntegrity(DataIntegrityViolationException ex) {
        log.error("Database integrity violation: {}", ex.getMostSpecificCause().getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiResponse.error(
                        "The request violated a data integrity constraint. " +
                        "Please check your input and try again."));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleGeneric(Exception ex) {
        log.error("Unhandled exception: ", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.error("An unexpected error occurred"));
    }
}