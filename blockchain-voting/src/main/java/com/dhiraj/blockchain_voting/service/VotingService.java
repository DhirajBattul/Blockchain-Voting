package com.dhiraj.blockchain_voting.service;

import com.dhiraj.blockchain_voting.dto.request.CastVoteRequest;
import com.dhiraj.blockchain_voting.dto.response.VoteResponse;
import com.dhiraj.blockchain_voting.entity.*;
import com.dhiraj.blockchain_voting.exception.*;
import com.dhiraj.blockchain_voting.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.PublicKey;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * VotingService — orchestrates the full vote-casting pipeline.
 *
 * Gate order:
 *   1. Resolve voter from JWT
 *   2. Validate election exists and is ACTIVE
 *   3. Validate candidate belongs to this election
 *   4. Duplicate vote check — pessimistic lock on VoterEligibility row
 *      (row created lazily on first attempt — any registered voter can vote)
 *   5. RSA digital signature verification
 *   6. Persist Vote + seal into Block (validator signs via ConsensusService)
 *
 * NOTE: No enrollment gate — any registered voter can vote in any active
 * election. Enrollment feature can be added later by introducing an
 * isEnrolled flag and replacing the orElseGet below with an orElseThrow.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VotingService {

    private final VoterRepository            voterRepository;
    private final ElectionRepository         electionRepository;
    private final CandidateRepository        candidateRepository;
    private final VoteRepository             voteRepository;
    private final VoterEligibilityRepository eligibilityRepository;
    private final BlockchainService          blockchainService;
    private final AuditService               auditService;
    private final CryptoService              cryptoService;
    private final ObjectMapper               objectMapper;

    @Transactional
    public VoteResponse castVote(CastVoteRequest request) {

        // ── 1. Resolve authenticated voter from JWT ───────────────────────────
        String email = SecurityContextHolder.getContext()
                .getAuthentication().getName();
        Voter voter = voterRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("Authenticated voter not found"));

        // ── 2. Validate election ──────────────────────────────────────────────
        Election election = electionRepository.findById(request.getElectionId())
                .orElseThrow(() -> new ElectionNotFoundException(
                        "Election not found: " + request.getElectionId()));

        if (!election.isActive()) {
            throw new ElectionNotActiveException(
                    "Election '" + election.getTitle() + "' is not currently active");
        }

        // ── 3. Validate candidate belongs to this election ────────────────────
        Candidate candidate = candidateRepository.findById(request.getCandidateId())
                .orElseThrow(() -> new CandidateNotFoundException(
                        "Candidate not found: " + request.getCandidateId()));

        if (!candidate.getElection().getElectionId().equals(election.getElectionId())) {
            throw new CandidateNotFoundException(
                    "Candidate does not belong to the specified election");
        }

        // ── 4. Duplicate vote check (pessimistic lock) ────────────────────────
        // Row is created lazily here — no prior enrollment needed.
        // The pessimistic write lock (SELECT FOR UPDATE) ensures two concurrent
        // requests for the same voter+election cannot both read hasVoted=false.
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

        // ── 5. RSA digital signature verification ─────────────────────────────
        // Payload the client must have signed: voterId:electionId:candidateId
        String signedPayload = voter.getVoterId()       + ":"
                             + election.getElectionId() + ":"
                             + candidate.getCandidateId();

        PublicKey publicKey = cryptoService.decodePublicKey(voter.getPublicKey());
        if (!cryptoService.verify(signedPayload, request.getDigitalSignature(), publicKey)) {
            throw new InvalidSignatureException(
                    "Digital signature verification failed — vote rejected");
        }

        // ── 6. Commit the vote ────────────────────────────────────────────────

        // Mark voter as having voted — still inside the locked transaction
        eligibility.setHasVoted(true);
        eligibility.setVotedAt(LocalDateTime.now());
        eligibilityRepository.save(eligibility);

        // Persist Vote entity
        Vote vote = Vote.builder()
                .voter(voter)
                .election(election)
                .candidate(candidate)
                .digitalSignature(request.getDigitalSignature())
                .isValid(true)
                .build();
        Vote savedVote = voteRepository.save(vote);

        // Seal into a Block — validator signs it via ConsensusService
        String voteDataJson = serializeVote(savedVote);
        Block block = blockchainService.appendBlock(voteDataJson);

        // Link block back to vote
        savedVote.setBlock(block);
        voteRepository.save(savedVote);

        // Update convenience counters (not authoritative — blockchain is)
        candidate.incrementVoteCount();
        candidateRepository.save(candidate);

        election.setTotalVotes(election.getTotalVotes() + 1);
        electionRepository.save(election);

        auditService.invalidateCache();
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
     * Serializes only the tamper-evident vote fields into the block's voteData.
     * This JSON is what gets hashed and signed — it must never change after sealing.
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
            throw new RuntimeException("Failed to serialize vote for block", e);
        }
    }
}