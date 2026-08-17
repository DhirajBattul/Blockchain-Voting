package com.dhiraj.blockchain_voting.dto.response;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Returned by GET /api/v1/votes/status?electionId={uuid}
 *
 * The frontend calls this immediately when the voter opens the vote page.
 * If hasVoted = true → show "You already voted" receipt view.
 * If hasVoted = false → show the candidate selection UI.
 *
 * This prevents the bad UX of letting the voter go through the entire
 * voting flow and only then getting a 409 Conflict from POST /api/v1/votes.
 */
@Data
@Builder
public class VoteStatusResponse {
    private UUID          electionId;
    private UUID          voterId;
    private boolean       hasVoted;

    /** Populated only when hasVoted = true, null otherwise */
    private LocalDateTime votedAt;

    /** Block details for the receipt — populated only when hasVoted = true */
    private Long          blockIndex;
    private String        blockHash;
}