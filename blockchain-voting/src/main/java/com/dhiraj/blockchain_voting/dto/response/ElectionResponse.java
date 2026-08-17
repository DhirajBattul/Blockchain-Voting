package com.dhiraj.blockchain_voting.dto.response;

import com.dhiraj.blockchain_voting.enums.ElectionStatus;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
public class ElectionResponse {
    private UUID           electionId;
    private String         title;
    private String         description;
    private LocalDateTime  startTime;
    private LocalDateTime  endTime;
    private ElectionStatus status;
    private int            totalVotes;
    private UUID          createdBy;
    private LocalDateTime createdAt;
    private List<CandidateResponse> candidates;

    @Data
    @Builder
    public static class CandidateResponse {
        private UUID   candidateId;
        private String name;
        private String party;
        private String description;
        private int    voteCount;
    }
}