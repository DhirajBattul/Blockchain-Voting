package com.dhiraj.blockchain_voting.dto.response;

import com.dhiraj.blockchain_voting.enums.Role;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Returned by GET /api/v1/voters/me
 *
 * Gives the frontend everything it needs to render the voter dashboard,
 * navbar (name, role), and profile page.
 *
 * publicKey is deliberately excluded — the frontend has no use for it
 * and exposing it unnecessarily widens the attack surface.
 */
@Data
@Builder
public class VoterProfileResponse {
    private UUID          voterId;
    private String        fullName;
    private String        email;
    private Role          role;
    private boolean       isRegistered;
    private LocalDateTime createdAt;
}