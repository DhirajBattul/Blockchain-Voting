package com.dhiraj.blockchain_voting.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * AuditCheckpoint stores the result of the last full chain verification.
 *
 * How it works:
 *   After a successful full verification, we record:
 *     - lastVerifiedIndex  : the blockIndex of the chain tip at that moment
 *     - lastVerifiedHash   : the currentHash of that tip block
 *     - verifiedAt         : when the verification ran
 *
 *   On the next audit request:
 *     - Blocks 0..lastVerifiedIndex → fast linkage check only (no RSA)
 *     - Blocks lastVerifiedIndex+1..tip → full RSA + hash + linkage check
 *
 *   If any old block's hash or linkage has changed since the checkpoint,
 *   the fast linkage check catches it because the chain of previousHash
 *   values is broken.
 *
 *   Only one row ever exists (id = 1L). Updated in place after each
 *   successful full verification.
 *
 * What this buys:
 *   - First call           → full verification of all N blocks (slow, expected)
 *   - Subsequent calls     → full verification of only NEW blocks since last check
 *   - Old blocks           → fast hash linkage check only
 *   - Tampered old block   → caught by linkage check (no RSA needed)
 *   - Tampered new block   → caught by full RSA check
 */
@Entity
@Table(name = "audit_checkpoint")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class AuditCheckpoint {

    @Id
    @Column(name = "id")
    @Builder.Default
    private Long id = 1L;  // singleton row — only one checkpoint exists

    /** blockIndex of the last block that was fully RSA-verified */
    @Column(name = "last_verified_index", nullable = false)
    @Builder.Default
    private Long lastVerifiedIndex = -1L;  // -1 means nothing verified yet

    /**
     * currentHash of the last fully verified block.
     * Used to detect if an already-verified block was tampered with
     * between checkpoints — if the chain linkage from this hash
     * to the current tip is unbroken, the old chain is intact.
     */
    @Column(name = "last_verified_hash", columnDefinition = "TEXT")
    private String lastVerifiedHash;

    /** How many blocks were verified in the last full run */
    @Column(name = "total_blocks_at_checkpoint")
    @Builder.Default
    private Long totalBlocksAtCheckpoint = 0L;

    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;
}