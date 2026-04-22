package com.dhiraj.blockchain_voting.entity;

import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

@Entity
@Table(name = "candidates")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class Candidate {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "candidate_id")
    private UUID candidateId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "election_id", nullable = false)
    private Election election;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "party")
    private String party;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "vote_count")
    @Builder.Default
    private int voteCount = 0;

    public void incrementVoteCount() {
        this.voteCount++;
    }
}