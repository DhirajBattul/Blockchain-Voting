package com.dhiraj.blockchain_voting.controller;

import com.dhiraj.blockchain_voting.dto.response.ApiResponse;
import com.dhiraj.blockchain_voting.dto.response.VoterProfileResponse;
import com.dhiraj.blockchain_voting.entity.Voter;
import com.dhiraj.blockchain_voting.exception.AuthenticatedVoterNotFoundException;
import com.dhiraj.blockchain_voting.repository.VoterRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/voters")
@RequiredArgsConstructor
public class VoterController {

    private final VoterRepository voterRepository;

    /**
     * GET /api/v1/voters/me
     * Requires: any valid JWT (VOTER or ADMIN)
     *
     * Used by:
     *   - Navbar: to display voter's name and role badge
     *   - Dashboard: to render the voter profile card
     *   - AuthContext: to rehydrate session after page refresh
     *
     * The frontend stores only the JWT in sessionStorage.
     * On page refresh, it calls this endpoint to restore
     * voterId, fullName, role into React state — no login required.
     */
    @GetMapping("/me")
    public ResponseEntity<ApiResponse<VoterProfileResponse>> getMyProfile() {
        String email = SecurityContextHolder.getContext()
                .getAuthentication().getName();

        Voter voter = voterRepository.findByEmail(email)
                .orElseThrow(AuthenticatedVoterNotFoundException::new);

        VoterProfileResponse profile = VoterProfileResponse.builder()
                .voterId(voter.getVoterId())
                .fullName(voter.getFullName())
                .email(voter.getEmail())
                .role(voter.getRole())
                .isRegistered(voter.isRegistered())
                .createdAt(voter.getCreatedAt())
                .build();

        return ResponseEntity.ok(ApiResponse.ok(profile));
    }
}