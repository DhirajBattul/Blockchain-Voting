package com.dhiraj.blockchain_voting.entity;

import com.dhiraj.blockchain_voting.enums.ElectionStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "elections")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class Election {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "election_id")
    private UUID electionId;

    @Column(name = "title", nullable = false)
    private String title;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "start_time", nullable = false)
    private LocalDateTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalDateTime endTime;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    private ElectionStatus status = ElectionStatus.DRAFT;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "total_votes")
    @Builder.Default
    private int totalVotes = 0;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @OneToMany(mappedBy = "election", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @Builder.Default
    private List<Candidate> candidates = new ArrayList<>();

    /**
     * Status is the sole gate — admin controls the lifecycle explicitly
     * via activate/close endpoints.
     * startTime and endTime are informational (shown on the UI) but are
     * NOT enforced by the application.
     */
    public boolean isActive() {
        return status == ElectionStatus.ACTIVE;
    }
}