package com.dhiraj.blockchain_voting.controller;

import com.dhiraj.blockchain_voting.dto.request.CastVoteRequest;
import com.dhiraj.blockchain_voting.dto.response.ApiResponse;
import com.dhiraj.blockchain_voting.dto.response.VoteResponse;
import com.dhiraj.blockchain_voting.service.VotingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/votes")
@RequiredArgsConstructor
public class VoteController {

    private final VotingService votingService;

    /**
     * POST /api/v1/votes
     *
     * Casts a vote. Requires a valid JWT (any authenticated voter).
     *
     * Request body must include:
     *   - electionId   : UUID of the active election
     *   - candidateId  : UUID of the chosen candidate
     *   - digitalSignature : Base64 RSA signature of "voterId:electionId:candidateId"
     *                        produced with the voter's private key
     */
    @PostMapping
    @PreAuthorize("hasRole('VOTER') or hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<VoteResponse>> castVote(
            @Valid @RequestBody CastVoteRequest request) {
        VoteResponse response = votingService.castVote(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response));
    }
}