package com.dhiraj.blockchain_voting.controller;

import com.dhiraj.blockchain_voting.dto.request.CreateAdminRequest;
import com.dhiraj.blockchain_voting.dto.request.LoginRequest;
import com.dhiraj.blockchain_voting.dto.request.RegisterRequest;
import com.dhiraj.blockchain_voting.dto.response.ApiResponse;
import com.dhiraj.blockchain_voting.dto.response.LoginResponse;
import com.dhiraj.blockchain_voting.dto.response.RegisterResponse;
import com.dhiraj.blockchain_voting.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {
 
    private final AuthService authService;
 
    /**
     * POST /api/v1/auth/register
     * Public — no token required.
     * Creates a VOTER account. Returns the RSA private key ONE TIME.
     */
    @PostMapping("/register")
    public ResponseEntity<ApiResponse<RegisterResponse>> register(
            @Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(authService.register(request)));
    }
 
    /**
     * POST /api/v1/auth/login
     * Public — no token required.
     * Works for both VOTER and ADMIN accounts.
     */
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<LoginResponse>> login(
            @Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(authService.login(request)));
    }
 
    /**
     * POST /api/v1/auth/admin/create
     * ADMIN only — requires Bearer token with ROLE_ADMIN.
     * Creates a new admin account. Useful for onboarding additional admins.
     * The first admin is always seeded at startup via AppConfig.
     */
    @PostMapping("/admin/create")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<RegisterResponse>> createAdmin(
            @Valid @RequestBody CreateAdminRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(authService.createAdmin(request)));
    }
} 
