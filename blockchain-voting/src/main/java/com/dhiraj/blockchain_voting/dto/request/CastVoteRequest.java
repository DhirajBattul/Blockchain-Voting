package com.dhiraj.blockchain_voting.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.UUID;

@Data
public class CastVoteRequest {

    @NotNull(message = "Election ID is required")
    private UUID electionId;

    @NotNull(message = "Candidate ID is required")
    private UUID candidateId;

    /**
     * RSA-2048 digital signature produced client-side.
     * Signed payload = voterId + ":" + electionId + ":" + candidateId
     * Signed with the voter's private key (never sent to the server).
     */
    @NotBlank(message = "Digital signature is required")
    private String digitalSignature;
}