package com.dhiraj.blockchain_voting.controller;

import com.dhiraj.blockchain_voting.dto.request.CastVoteRequest;
import com.dhiraj.blockchain_voting.dto.response.ApiResponse;
import com.dhiraj.blockchain_voting.dto.response.VoteResponse;
import com.dhiraj.blockchain_voting.dto.response.VoteStatusResponse;
import com.dhiraj.blockchain_voting.entity.Vote;
import com.dhiraj.blockchain_voting.entity.Voter;
import com.dhiraj.blockchain_voting.entity.VoterEligibility;
import com.dhiraj.blockchain_voting.repository.VoteRepository;
import com.dhiraj.blockchain_voting.repository.VoterEligibilityRepository;
import com.dhiraj.blockchain_voting.repository.VoterRepository;
import com.dhiraj.blockchain_voting.service.VotingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/votes")
@RequiredArgsConstructor
public class VoteController {

    private final VotingService              votingService;
    private final VoterRepository            voterRepository;
    private final VoteRepository             voteRepository;
    private final VoterEligibilityRepository eligibilityRepository;

    /**
     * GET /api/v1/votes/status?electionId={uuid}
     * Requires: VOTER or ADMIN JWT
     *
     * The vote page calls this first before rendering anything.
     *   hasVoted = false → show candidate selection UI
     *   hasVoted = true  → show "already voted" receipt with blockIndex + blockHash
     *
     * Prevents the bad UX of: voter selects candidate, clicks vote, gets 409.
     */
    @GetMapping("/status")
    @PreAuthorize("hasRole('VOTER') or hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<VoteStatusResponse>> getVoteStatus(
            @RequestParam UUID electionId) {

        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        Voter voter = voterRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("Voter not found"));

        Optional<VoterEligibility> eligibility =
                eligibilityRepository.findByVoterVoterIdAndElectionElectionId(
                        voter.getVoterId(), electionId);

        // No row or hasVoted=false → not yet voted
        if (eligibility.isEmpty() || !eligibility.get().isHasVoted()) {
            return ResponseEntity.ok(ApiResponse.ok(
                    VoteStatusResponse.builder()
                            .electionId(electionId)
                            .voterId(voter.getVoterId())
                            .hasVoted(false)
                            .build()
            ));
        }

        // Already voted — fetch block details for receipt
        VoterEligibility ve = eligibility.get();
        Long blockIndex = null;
        String blockHash = null;

        Optional<Vote> vote = voteRepository
                .findByVoterVoterIdAndElectionElectionId(voter.getVoterId(), electionId);

        if (vote.isPresent() && vote.get().getBlock() != null) {
            blockIndex = vote.get().getBlock().getBlockIndex();
            blockHash  = vote.get().getBlock().getCurrentHash();
        }

        return ResponseEntity.ok(ApiResponse.ok(
                VoteStatusResponse.builder()
                        .electionId(electionId)
                        .voterId(voter.getVoterId())
                        .hasVoted(true)
                        .votedAt(ve.getVotedAt())
                        .blockIndex(blockIndex)
                        .blockHash(blockHash)
                        .build()
        ));
    }

    /**
     * POST /api/v1/votes
     * Requires: VOTER or ADMIN JWT
     */
    @PostMapping
    @PreAuthorize("hasRole('VOTER') or hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<VoteResponse>> castVote(
            @Valid @RequestBody CastVoteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(votingService.castVote(request)));
    }
}