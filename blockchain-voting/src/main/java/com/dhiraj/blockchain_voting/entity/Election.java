package com.dhiraj.blockchain_voting.entity;

import com.dhiraj.blockchain_voting.enums.ElectionStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(
	    name = "elections",
	    indexes = {
	        @Index(name = "idx_elections_status",     columnList = "status"),
	        @Index(name = "idx_elections_created_at", columnList = "created_at")
	    }
	)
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
     * Fix #6: Enforces BOTH the admin lifecycle status AND the declared time window.
     *
     * An election is active for voting only when:
     *   1. Admin has set status = ACTIVE (explicit lifecycle control)
     *   2. Current time is within [startTime, endTime]
     *
     * Why both?
     *   Status alone: admin must remember to close elections — can be forgotten.
     *   Time alone: admin cannot open an election early or extend it.
     *   Both: admin controls lifecycle; time window prevents voting outside declared hours.
     *
     * Impact on admin workflow:
     *   - Admin activates before startTime → voters cannot vote until startTime arrives
     *   - endTime passes → voting stops automatically even if admin forgets to close
     *   - Admin can still close early by setting status=CLOSED explicitly
     */
    public boolean isActive() {
        LocalDateTime now = LocalDateTime.now();
        return status == ElectionStatus.ACTIVE
                && now.isAfter(startTime)
                && now.isBefore(endTime);
    }
}