package com.dhiraj.blockchain_voting.service;

import com.dhiraj.blockchain_voting.dto.request.CastVoteRequest;
import com.dhiraj.blockchain_voting.dto.response.VoteResponse;
import com.dhiraj.blockchain_voting.entity.*;
import com.dhiraj.blockchain_voting.exception.*;
import com.dhiraj.blockchain_voting.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.PublicKey;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Fix #7 (corrected): Handles DataIntegrityViolationException from the votes
 *   unique constraint (uq_vote_voter_election) as a DuplicateVoteException.
 *   This catches the race condition where two concurrent requests both pass
 *   the pessimistic-lock eligibility check and both attempt to insert a vote
 *   row — the DB rejects the second one and we convert that DB error into a
 *   clean 409 response.
 *
 *   Two bugs in the original version of this fix, now corrected:
 *
 *   1. The try/catch was wrapped around the OUTER @Transactional method
 *      (castVote), catching around a call to doCastVote(). With Spring's
 *      proxy-based transaction management, the commit (and therefore the
 *      flush that would actually trigger the unique-constraint check) runs
 *      in the TransactionInterceptor AFTER castVote()'s method body has
 *      already returned — i.e. outside the try/catch entirely. Since
 *      voteRepository.save() only queues the INSERT, the constraint
 *      violation could be thrown at commit time and escape uncaught,
 *      surfacing as a raw 500 instead of a clean 409.
 *      Fix: call voteRepository.saveAndFlush(vote) so the INSERT — and any
 *      constraint violation — happens synchronously, inside the try/catch
 *      that surrounds it, before the method returns.
 *
 *   2. The catch was too broad: DataIntegrityViolationException is thrown
 *      for ANY constraint violation (FK violation, NOT NULL, etc.), not
 *      just a duplicate vote. Blindly converting all of them to
 *      DuplicateVoteException could tell a voter "you already voted" when
 *      the real cause was unrelated bad data.
 *      Fix: only convert to DuplicateVoteException when the violated
 *      constraint is actually uq_vote_voter_election; otherwise rethrow the
 *      original exception so it surfaces as an unexpected error rather than
 *      a misleading duplicate-vote message.
 *
 * Fix #20: Replaced all RuntimeException usages with specific domain
 *   exceptions: AuthenticatedVoterNotFoundException, VoteSerializationException.
 *
 * Fix #6 note: Election.isActive() now enforces the time window (startTime/endTime)
 *   in addition to status=ACTIVE. No change needed here — we still call
 *   election.isActive() which now includes the time check.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VotingService {

    /** Must match the unique constraint name on Vote (voter_id, election_id). */
    private static final String DUPLICATE_VOTE_CONSTRAINT = "uq_vote_voter_election";

    private final VoterRepository            voterRepository;
    private final ElectionRepository         electionRepository;
    private final CandidateRepository        candidateRepository;
    private final VoteRepository             voteRepository;
    private final VoterEligibilityRepository eligibilityRepository;
    private final BlockchainService          blockchainService;
    private final CryptoService              cryptoService;
    private final ObjectMapper               objectMapper;

    @Transactional
    public VoteResponse castVote(CastVoteRequest request) {
        return doCastVote(request);
    }

    private VoteResponse doCastVote(CastVoteRequest request) {

        // ── 1. Resolve authenticated voter from JWT ───────────────────────────
        String email = SecurityContextHolder.getContext()
                .getAuthentication().getName();
        // Fix #20: replaced RuntimeException with domain exception
        Voter voter = voterRepository.findByEmail(email)
                .orElseThrow(AuthenticatedVoterNotFoundException::new);

        // ── 2. Validate election exists and is ACTIVE within time window ──────
        // Election.isActive() now checks BOTH status=ACTIVE AND time window
        Election election = electionRepository.findById(request.getElectionId())
                .orElseThrow(() -> new ElectionNotFoundException(
                        "Election not found: " + request.getElectionId()));

        if (!election.isActive()) {
            throw new ElectionNotActiveException(
                    "Election '" + election.getTitle() + "' is not currently accepting votes. " +
                    "Status: " + election.getStatus() +
                    " | Window: " + election.getStartTime() + " – " + election.getEndTime());
        }

        // ── 3. Validate candidate belongs to this election ────────────────────
        Candidate candidate = candidateRepository.findById(request.getCandidateId())
                .orElseThrow(() -> new CandidateNotFoundException(
                        "Candidate not found: " + request.getCandidateId()));

        if (!candidate.getElection().getElectionId().equals(election.getElectionId())) {
            throw new CandidateNotFoundException(
                    "Candidate does not belong to the specified election");
        }

        // ── 4. Pessimistic-lock duplicate vote check ──────────────────────────
        // Locks an existing VoterEligibility row if present.
        // If no row exists, creates a new one (lazy — no prior enrollment needed).
        // The votes unique constraint (fix #7) handles the race where no row exists.
        VoterEligibility eligibility = eligibilityRepository
                .findByVoterAndElectionForUpdate(voter.getVoterId(), election.getElectionId())
                .orElseGet(() -> VoterEligibility.builder()
                        .voter(voter)
                        .election(election)
                        .hasVoted(false)
                        .build());

        if (eligibility.isHasVoted()) {
            throw new DuplicateVoteException(
                    "You have already voted in election: '" + election.getTitle() + "'");
        }

        // ── 5. RSA signature verification ─────────────────────────────────────
        String signedPayload = voter.getVoterId()       + ":"
                             + election.getElectionId() + ":"
                             + candidate.getCandidateId();

        PublicKey publicKey = cryptoService.decodePublicKey(voter.getPublicKey());
        if (!cryptoService.verify(signedPayload, request.getDigitalSignature(), publicKey)) {
            throw new InvalidSignatureException(
                    "Digital signature verification failed — vote rejected");
        }

        // ── 6. Commit the vote ────────────────────────────────────────────────

        eligibility.setHasVoted(true);
        eligibility.setVotedAt(LocalDateTime.now());
        eligibilityRepository.save(eligibility);

        Vote vote = Vote.builder()
                .voter(voter)
                .election(election)
                .candidate(candidate)
                .digitalSignature(request.getDigitalSignature())
                .isValid(true)
                .build();

        // Fix #7 (corrected): saveAndFlush forces the INSERT — and therefore
        // any unique-constraint violation — to happen right here, inside this
        // try/catch, rather than being deferred to commit time where it would
        // escape uncaught. Only the specific duplicate-vote constraint is
        // converted to a business exception; any other integrity violation
        // (FK, NOT NULL, etc.) is rethrown as-is so it isn't misreported as
        // "you already voted".
        Vote savedVote;
        try {
            savedVote = voteRepository.saveAndFlush(vote);
        } catch (DataIntegrityViolationException ex) {
            if (isDuplicateVoteConstraint(ex)) {
                log.warn("Duplicate vote detected via DB constraint for voter {} election {}",
                        voter.getVoterId(), election.getElectionId());
                throw new DuplicateVoteException(
                        "You have already voted in election: '" + election.getTitle() + "'");
            }
            throw ex;
        }

        // Seal into a block — synchronized in BlockchainService prevents index races
        String voteDataJson = serializeVote(savedVote);
        Block block = blockchainService.appendBlock(voteDataJson);

        savedVote.setBlock(block);
        voteRepository.save(savedVote);

        candidate.incrementVoteCount();
        candidateRepository.save(candidate);

        election.setTotalVotes(election.getTotalVotes() + 1);
        electionRepository.save(election);

        log.info("Vote cast: voter={} election='{}' candidate='{}' block=#{}",
                voter.getEmail(), election.getTitle(),
                candidate.getName(), block.getBlockIndex());

        return VoteResponse.builder()
                .voteId(savedVote.getVoteId())
                .blockId(block.getBlockId())
                .blockIndex(block.getBlockIndex())
                .blockHash(block.getCurrentHash())
                .electionId(election.getElectionId())
                .electionTitle(election.getTitle())
                .candidateId(candidate.getCandidateId())
                .candidateName(candidate.getName())
                .votedAt(savedVote.getCreatedAt())
                .message("Vote cast and sealed in block #" + block.getBlockIndex())
                .build();
    }

    /**
     * Checks whether a DataIntegrityViolationException was caused specifically
     * by the votes unique constraint (one vote per voter per election), rather
     * than some other integrity violation (FK mismatch, NOT NULL, etc.).
     *
     * Postgres/Hibernate surface the constraint name in the exception's cause
     * chain (typically a ConstraintViolationException / SQLException message
     * containing the constraint name), so we check the full cause chain's
     * messages for it rather than assuming any DataIntegrityViolationException
     * means "duplicate vote".
     */
    private boolean isDuplicateVoteConstraint(DataIntegrityViolationException ex) {
        Throwable cause = ex;
        while (cause != null) {
            String message = cause.getMessage();
            if (message != null && message.toLowerCase().contains(DUPLICATE_VOTE_CONSTRAINT)) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    /**
     * Serializes the tamper-evident vote fields into the block's voteData.
     *
     * Fix #9 note: voterId IS included in voteData inside the block (needed
     * for audit integrity — the block must commit to who voted).
     * It is stripped from the PUBLIC audit response by AuditService.sanitizeVoteData()
     * before being sent to the frontend. The raw voteData inside the block
     * intentionally retains voter identity for cryptographic integrity.
     */
    private String serializeVote(Vote vote) {
        try {
            Map<String, String> payload = new HashMap<>();
            payload.put("voteId",      vote.getVoteId().toString());
            payload.put("voterId",     vote.getVoter().getVoterId().toString());
            payload.put("electionId",  vote.getElection().getElectionId().toString());
            payload.put("candidateId", vote.getCandidate().getCandidateId().toString());
            payload.put("signature",   vote.getDigitalSignature());
            payload.put("timestamp",   vote.getCreatedAt().toString());
            return objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            // Fix #20: specific exception instead of RuntimeException
            throw new VoteSerializationException(
                    "Failed to serialize vote for block sealing", e);
        }
    }
}