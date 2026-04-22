package com.dhiraj.blockchain_voting.dto.response;

import com.dhiraj.blockchain_voting.enums.Role;
import lombok.Builder;
import lombok.Data;

import java.util.UUID;

/**
 * Returned on successful registration.
 * privateKey is included ONCE here and never stored on the server.
 * The voter must save it securely — it is required to sign votes.
 */
@Data
@Builder
public class RegisterResponse {
    private UUID   voterId;
    private String email;
    private String fullName;
    private Role   role;

    // Base64-encoded RSA-2048 private key — ONE-TIME delivery
    private String privateKey;

    // Base64-encoded RSA-2048 public key (for reference)
    private String publicKey;

    private String message;
}