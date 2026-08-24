package com.dhiraj.blockchain_voting.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(
	    name = "blocks",
	    indexes = {
	        @Index(name = "idx_blocks_block_index",  columnList = "block_index", unique = true),
	        @Index(name = "idx_blocks_validator_id", columnList = "validator_id"),
	        @Index(name = "idx_blocks_created_at",   columnList = "created_at")
	    }
	)
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class Block {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "block_id")
    private UUID blockId;

    // Sequential position in the chain (genesis = 0)
    @Column(name = "block_index", nullable = false, unique=true)
    private Long blockIndex;

    // Hash of the previous block — this is what chains them together
    @Column(name = "previous_hash", nullable = false, columnDefinition = "TEXT")
    private String previousHash;

    /**
     * SHA-256 hash of (blockIndex | previousHash | voteData | createdAt).
     * Computed deterministically — no nonce, no mining.
     * Integrity is guaranteed by the validator's cryptographic signature,
     * not by computational work.
     */
    @Column(name = "current_hash", nullable = false, columnDefinition = "TEXT")
    private String currentHash;

    /** JSON-serialized vote payload sealed into this block. */
    @Column(name = "vote_data", nullable = false, columnDefinition = "TEXT")
    private String voteData;

    /**
     * RSA-2048 digital signature of currentHash, produced by the validator's private key.
     * Stored as Base64.
     *
     * During audit, this is verified against the validator's stored public key.
     * A rogue DB row with a fake validator_id CANNOT pass audit — only the real
     * private key can produce a signature that verifies against the stored public key.
     */
    @Column(name = "validator_signature", nullable = false, columnDefinition = "TEXT")
    private String validatorSignature;

    /** FK to the Validator that signed this block. */
    @Column(name = "validator_id", nullable = false)
    private UUID validatorId;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();
}