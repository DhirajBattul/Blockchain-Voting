package com.dhiraj.blockchain_voting.controller;

import com.dhiraj.blockchain_voting.dto.response.ApiResponse;
import com.dhiraj.blockchain_voting.dto.response.AuditResponse;
import com.dhiraj.blockchain_voting.dto.response.TallyResponse;
import com.dhiraj.blockchain_voting.service.AuditService;
import com.dhiraj.blockchain_voting.service.TallyService;

import lombok.RequiredArgsConstructor;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/audit")
@RequiredArgsConstructor
public class AuditController {

    private final AuditService auditService;
    private final TallyService tallyService;

    /**
     * GET /api/v1/audit/verify
     *
     * Publicly accessible. Traverses the full chain and for each block:
     *   - Recomputes the SHA-256 hash and compares to stored value
     *   - Verifies the validator's RSA signature against the stored public key
     *   - Checks previousHash chain linkage
     *
     * Returns a full block-by-block integrity report.
     * No authentication required — transparency is the point.
     */
    @GetMapping("/verify")
    public ResponseEntity<ApiResponse<AuditResponse>> verifyChain() {
        return ResponseEntity.ok(ApiResponse.ok(auditService.verifyChain()));
    }
 
    

}