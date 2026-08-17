package com.dhiraj.blockchain_voting.controller;

import com.dhiraj.blockchain_voting.dto.request.CreateElectionRequest;
import com.dhiraj.blockchain_voting.dto.response.ApiResponse;
import com.dhiraj.blockchain_voting.dto.response.ElectionResponse;
import com.dhiraj.blockchain_voting.dto.response.PagedResponse;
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
    private final TallyService    tallyService;

    // ── Public read endpoints ────────────────────────────────────────────────

    /**
     * GET /api/v1/elections?page=0&size=10
     * Paginated — newest elections first.
     * Frontend elections list page uses this with infinite scroll or page buttons.
     */
    @GetMapping
    public ResponseEntity<ApiResponse<PagedResponse<ElectionResponse>>> getAllElections(
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(ApiResponse.ok(
                electionService.getAllElectionsPaged(page, size)));
    }

    @GetMapping("/active")
    public ResponseEntity<ApiResponse<List<ElectionResponse>>> getActiveElections() {
        return ResponseEntity.ok(ApiResponse.ok(electionService.getActiveElections()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ElectionResponse>> getElection(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(electionService.getElection(id)));
    }

    /**
     * GET /api/v1/elections/{id}/results
     * Public — only works when election is CLOSED or TALLIED.
     * Returns 400 for DRAFT or ACTIVE elections (backend enforces this in TallyService).
     */
    @GetMapping("/{id}/results")
    public ResponseEntity<ApiResponse<TallyResponse>> getElectionResults(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(tallyService.computeTally(id)));
    }

    // ── Admin: election lifecycle ────────────────────────────────────────────

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ElectionResponse>> createElection(
            @Valid @RequestBody CreateElectionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(electionService.createElection(request)));
    }

    @PutMapping("/{id}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ElectionResponse>> activateElection(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(electionService.activateElection(id)));
    }

    @PutMapping("/{id}/close")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ElectionResponse>> closeElection(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(electionService.closeElection(id)));
    }
}