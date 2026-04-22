package com.dhiraj.blockchain_voting.dto.response;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
public class VoteResponse {
    private UUID          voteId;
    private UUID          blockId;
    private Long          blockIndex;
    private String        blockHash;
    private UUID          electionId;
    private String        electionTitle;
    private UUID          candidateId;
    private String        candidateName;
    private LocalDateTime votedAt;
    private String        message;
}