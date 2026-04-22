package com.dhiraj.blockchain_voting.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class CreateElectionRequest {

    @NotBlank(message = "Title is required")
    private String title;

    private String description;

    @NotNull(message = "Start time is required")
    private LocalDateTime startTime;

    @NotNull(message = "End time is required")
    private LocalDateTime endTime;

    @NotEmpty(message = "At least one candidate is required")
    private List<CandidateRequest> candidates;

    @Data
    public static class CandidateRequest {
        @NotBlank(message = "Candidate name is required")
        private String name;
        private String party;
        private String description;
    }
}