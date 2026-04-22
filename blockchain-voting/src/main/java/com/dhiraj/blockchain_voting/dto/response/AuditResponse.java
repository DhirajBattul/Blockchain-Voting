package com.dhiraj.blockchain_voting.dto.response;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
public class AuditResponse {

    private boolean       chainValid;
    private long          totalBlocks;
    private long          totalVotes;
    private String        latestBlockHash;
    private LocalDateTime verifiedAt;
    private String        message;
    private List<BlockSummary> blocks;

    @Data
    @Builder
    public static class BlockSummary {
        private UUID          blockId;
        private Long          blockIndex;
        private String        currentHash;
        private String        previousHash;
        private Long          nonce;
        private UUID          validatorId;
        private LocalDateTime createdAt;
        private boolean       hashValid;
    }
}