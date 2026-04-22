package com.dhiraj.blockchain_voting.entity;

import com.dhiraj.blockchain_voting.enums.Role;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "voters")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class Voter {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "voter_id")
    private UUID voterId;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(name = "email", nullable = false, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    // Base64-encoded RSA-2048 public key — stored so server can verify vote signatures
    @Column(name = "public_key", nullable = false, columnDefinition = "TEXT")
    private String publicKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false)
    @Builder.Default
    private Role role = Role.VOTER;

    @Column(name = "is_registered", nullable = false)
    @Builder.Default
    private boolean isRegistered = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();
}