package com.dhiraj.blockchain_voting.controller;

import com.dhiraj.blockchain_voting.dto.request.CreateElectionRequest;
import com.dhiraj.blockchain_voting.dto.response.ApiResponse;
import com.dhiraj.blockchain_voting.dto.response.ElectionResponse;
import com.dhiraj.blockchain_voting.dto.response.TallyResponse;
import com.dhiraj.blockchain_voting.service.ElectionService;
import com.dhiraj.blockchain_voting.service.TallyService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/elections")
@RequiredArgsConstructor
public class ElectionController {

    private final ElectionService electionService;
    private final TallyService tallyService;

    /** GET /api/v1/elections — public, returns all elections */
    @GetMapping
    public ResponseEntity<ApiResponse<List<ElectionResponse>>> getAllElections() {
        return ResponseEntity.ok(ApiResponse.ok(electionService.getAllElections()));
    }

    /** GET /api/v1/elections/active — public */
    @GetMapping("/active")
    public ResponseEntity<ApiResponse<List<ElectionResponse>>> getActiveElections() {
        return ResponseEntity.ok(ApiResponse.ok(electionService.getActiveElections()));
    }

    /** GET /api/v1/elections/{id} — public */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ElectionResponse>> getElection(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(electionService.getElection(id)));
    }
    
    
    /**
     * GET /api/v1/elections/{id}/results
     * Public — no token required.
     *
     * Convenience alias for GET /api/v1/audit/tally/{id}.
     * Returns the blockchain-verified tally for this election:
     *   - Winner declaration (or tie)
     *   - Ranked candidate list with vote counts + percentages
     *   - Chain validity flag
     *   - Tamper detection (blockchain count vs DB count per candidate)
     */
    @GetMapping("/{id}/results")
    public ResponseEntity<ApiResponse<TallyResponse>> getElectionResults(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(tallyService.computeTally(id)));
    }

    /** POST /api/v1/elections — ADMIN only */
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ElectionResponse>> createElection(
            @Valid @RequestBody CreateElectionRequest request) {
        ElectionResponse response = electionService.createElection(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(response));
    }

    /** PUT /api/v1/elections/{id}/activate — ADMIN only */
    @PutMapping("/{id}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ElectionResponse>> activateElection(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(electionService.activateElection(id)));
    }

    /** PUT /api/v1/elections/{id}/close — ADMIN only */
    @PutMapping("/{id}/close")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ElectionResponse>> closeElection(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(electionService.closeElection(id)));
    }
}