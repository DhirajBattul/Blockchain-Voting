package com.dhiraj.blockchain_voting.controller;

import com.dhiraj.blockchain_voting.dto.response.ApiResponse;
import com.dhiraj.blockchain_voting.entity.Voter;
import com.dhiraj.blockchain_voting.repository.VoterRepository;
import com.dhiraj.blockchain_voting.service.CryptoService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.security.PrivateKey;

/**
 * DEV-ONLY controller — active only when spring.profiles.active=dev
 *
 * Disable for production by setting spring.profiles.active=prod
 * or removing the spring.profiles.active line entirely.
 *
 * NEVER expose this in production — it accepts private keys over the network.
 */
@RestController
@RequestMapping("/api/v1/dev")
@RequiredArgsConstructor
@Profile("dev")
public class DevToolsController {

    private final CryptoService   cryptoService;
    private final VoterRepository voterRepository;

    /**
     * POST /api/v1/dev/sign
     * Requires: Bearer token (voter must be logged in)
     *
     * voterId is resolved from the JWT — you do NOT need to supply it.
     *
     * Request body:
     * {
     *   "electionId":       "uuid",
     *   "candidateId":      "uuid",
     *   "base64PrivateKey": "MIIEv..."
     * }
     */
    @PostMapping("/sign")
    public ResponseEntity<ApiResponse<SignResponse>> generateSignature(
            @Valid @RequestBody SignRequest request) {

        // Resolve voterId from the JWT — same way VotingService does it
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        Voter voter = voterRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("Authenticated voter not found"));

        String voterId = voter.getVoterId().toString();

        // Build the exact payload VotingService will verify
        String payload = voterId
                + ":" + request.getElectionId()
                + ":" + request.getCandidateId();

        // Sign it using the voter's private key
        PrivateKey privateKey = cryptoService.decodePrivateKey(request.getBase64PrivateKey());
        String signature = cryptoService.sign(payload, privateKey);

        SignResponse response = new SignResponse();
        response.setVoterId(voterId);
        response.setPayload(payload);
        response.setDigitalSignature(signature);
        response.setReadyToUse(buildVoteJson(
                request.getElectionId(),
                request.getCandidateId(),
                signature));

        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    // ── Inner DTOs ───────────────────────────────────────────────────────────

    @Data
    public static class SignRequest {
        // No voterId — resolved from JWT

        @NotBlank(message = "electionId is required")
        private String electionId;

        @NotBlank(message = "candidateId is required")
        private String candidateId;

        @NotBlank(message = "base64PrivateKey is required")
        private String base64PrivateKey;
    }

    @Data
    public static class SignResponse {
        /** Resolved from JWT — shown for reference */
        private String voterId;

        /** The exact string that was signed */
        private String payload;

        /** Paste this into POST /api/v1/votes as digitalSignature */
        private String digitalSignature;

        /** Complete ready-to-use JSON body for POST /api/v1/votes */
        private String readyToUse;
    }

    private String buildVoteJson(String electionId, String candidateId, String signature) {
        return String.format("""
                {
                  "electionId": "%s",
                  "candidateId": "%s",
                  "digitalSignature": "%s"
                }""", electionId, candidateId, signature);
    }
}