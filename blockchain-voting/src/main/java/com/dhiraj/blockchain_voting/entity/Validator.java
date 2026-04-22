package com.dhiraj.blockchain_voting.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "validators")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class Validator {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "validator_id")
    private UUID validatorId;

    @Column(name = "name", nullable = false)
    private String name;

    /**
     * Base64-encoded RSA-2048 public key.
     * Stored in plaintext — public keys are meant to be shared.
     * Used by AuditService to verify block signatures.
     */
    @Column(name = "public_key", nullable = false, columnDefinition = "TEXT")
    private String publicKey;

    /**
     * AES-256-GCM encrypted RSA-2048 private key.
     * Format: Base64(iv) + ":" + Base64(ciphertext)
     *
     * The encryption key comes from app.validator.encryption-key
     * in application.properties — never hardcoded here.
     *
     * This survives server restarts. On startup, ValidatorKeyStore
     * decrypts this field and loads the private key into memory.
     * The same key pair is used forever — no more "time bomb".
     */
    @Column(name = "encrypted_private_key", nullable = false, columnDefinition = "TEXT")
    private String encryptedPrivateKey;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private boolean isActive = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();
}