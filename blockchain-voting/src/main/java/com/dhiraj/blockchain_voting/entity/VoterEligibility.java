package com.dhiraj.blockchain_voting.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(
	    name = "voter_eligibility",
	    uniqueConstraints = @UniqueConstraint(
	        name = "uq_voter_election",
	        columnNames = {"voter_id", "election_id"}
	    ),
	    indexes = {
	        @Index(name = "idx_eligibility_voter_election", columnList = "voter_id, election_id"),
	        @Index(name = "idx_eligibility_election_id",    columnList = "election_id")
	    }
	)
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class VoterEligibility {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id")
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "voter_id", nullable = false)
    private Voter voter;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "election_id", nullable = false)
    private Election election;

    // Flipped to true the moment a vote is accepted — checked before every cast
    @Column(name = "has_voted", nullable = false)
    @Builder.Default
    private boolean hasVoted = false;

    @Column(name = "voted_at")
    private LocalDateTime votedAt;
}
