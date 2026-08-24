package com.dhiraj.blockchain_voting.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(
	    name = "votes",
	    uniqueConstraints = {
	        @UniqueConstraint(
	            name = "uq_vote_voter_election",
	            columnNames = {"voter_id", "election_id"}
	        )
	    },
	    indexes = {
	        @Index(name = "idx_votes_voter_election", columnList = "voter_id, election_id"),
	        @Index(name = "idx_votes_election_id",    columnList = "election_id"),
	        @Index(name = "idx_votes_created_at",     columnList = "created_at")
	    }
	)
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class Vote {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "vote_id")
    private UUID voteId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "voter_id", nullable = false)
    private Voter voter;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "election_id", nullable = false)
    private Election election;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "candidate_id", nullable = false)
    private Candidate candidate;

    // Points to the block this vote is sealed inside
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "block_id")
    private Block block;

    // RSA signature: sign(voterId + electionId + candidateId, voterPrivateKey)
    @Column(name = "digital_signature", nullable = false, columnDefinition = "TEXT")
    private String digitalSignature;

    @Column(name = "is_valid", nullable = false)
    @Builder.Default
    private boolean isValid = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();
}