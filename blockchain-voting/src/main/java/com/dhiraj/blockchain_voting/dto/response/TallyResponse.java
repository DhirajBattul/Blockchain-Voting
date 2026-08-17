package com.dhiraj.blockchain_voting.dto.response;

import com.dhiraj.blockchain_voting.enums.ElectionStatus;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Full election result derived by traversing the blockchain.
 *
 * Two vote counts are returned per candidate so consumers can see
 * both sources and compare them:
 *
 *   blockchainVoteCount  — counted by parsing every block's voteData JSON
 *                          This is the authoritative, tamper-evident count.
 *
 *   dbVoteCount          — the candidate.voteCount column in the DB
 *                          This is a convenience counter updated at cast time.
 *                          It can diverge from the blockchain count if the DB
 *                          was tampered with — a mismatch is a red flag.
 *
 * If chainValid = false the results are marked UNVERIFIED and should not
 * be treated as authoritative.
 */
@Data
@Builder
public class TallyResponse {

    private UUID           electionId;
    private String         electionTitle;
    private ElectionStatus electionStatus;
    private int            totalVotesOnChain;  // total vote blocks found on chain
    private int            totalVotesInDb;     // election.totalVotes column

    /**
     * True if every block in the chain passed hash + signature + linkage checks.
     * If false, treat these results as UNVERIFIED.
     */
    private boolean        chainValid;

    /** Whether the blockchain count matches the DB counter for every candidate */
    private boolean        countsMatch;

    private CandidateResult winner;           // null if no votes cast yet
    private boolean         isTie;

    private List<CandidateResult> results;   // ranked highest to lowest

    private LocalDateTime tallyComputedAt;
    private String        message;

    @Data
    @Builder
    public static class CandidateResult {
        private UUID   candidateId;
        private String name;
        private String party;
        private String description;
        private int    rank;

        /** Authoritative count — derived from blockchain traversal */
        private int    blockchainVoteCount;

        /** DB counter — should match blockchainVoteCount if nothing was tampered */
        private int    dbVoteCount;

        /** True if blockchain count == DB count for this candidate */
        private boolean countVerified;

        private double votePercentage;       // out of total votes on chain
    }
}