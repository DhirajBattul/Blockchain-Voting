package com.dhiraj.blockchain_voting.service;

import com.dhiraj.blockchain_voting.dto.request.CreateAdminRequest;
import com.dhiraj.blockchain_voting.dto.request.LoginRequest;
import com.dhiraj.blockchain_voting.dto.request.RegisterRequest;
import com.dhiraj.blockchain_voting.dto.response.LoginResponse;
import com.dhiraj.blockchain_voting.dto.response.RegisterResponse;
import com.dhiraj.blockchain_voting.entity.Voter;
import com.dhiraj.blockchain_voting.enums.Role;
import com.dhiraj.blockchain_voting.exception.DuplicateVoterException;
import com.dhiraj.blockchain_voting.repository.VoterRepository;
import com.dhiraj.blockchain_voting.security.JwtService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.KeyPair;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final VoterRepository       voterRepository;
    private final CryptoService         cryptoService;
    private final PasswordEncoder       passwordEncoder;
    private final JwtService            jwtService;
    private final AuthenticationManager authManager;

    // ── Voter registration ───────────────────────────────────────────────────

    /**
     * Open registration: any person can create a VOTER account.
     * RSA key pair is generated here. Private key returned once — never stored.
     */
    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        if (voterRepository.existsByEmail(request.getEmail())) {
            throw new DuplicateVoterException("Email already registered: " + request.getEmail());
        }

        KeyPair kp = cryptoService.generateKeyPair();
        String encodedPublicKey  = cryptoService.encodePublicKey(kp.getPublic());
        String encodedPrivateKey = cryptoService.encodePrivateKey(kp.getPrivate());

        Voter voter = Voter.builder()
                .fullName(request.getFullName())
                .email(request.getEmail())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .publicKey(encodedPublicKey)
                .role(Role.VOTER)
                .isRegistered(true)
                .build();

        Voter saved = voterRepository.save(voter);
        log.info("Voter registered: {} ({})", saved.getEmail(), saved.getVoterId());

        return RegisterResponse.builder()
                .voterId(saved.getVoterId())
                .email(saved.getEmail())
                .fullName(saved.getFullName())
                .role(saved.getRole())
                .publicKey(encodedPublicKey)
                .privateKey(encodedPrivateKey)
                .message("Registration successful. Store your private key — it will NOT be shown again.")
                .build();
    }

    // ── Admin creation (ADMIN-only action) ───────────────────────────────────

    /**
     * Creates a new ADMIN account. Only callable by an existing ADMIN.
     * Secured at the controller layer with @PreAuthorize("hasRole('ADMIN')").
     *
     * Admins also get an RSA key pair so they can participate in votes if needed.
     */
    @Transactional
    public RegisterResponse createAdmin(CreateAdminRequest request) {
        if (voterRepository.existsByEmail(request.getEmail())) {
            throw new DuplicateVoterException("Email already registered: " + request.getEmail());
        }

        KeyPair kp = cryptoService.generateKeyPair();
        String encodedPublicKey  = cryptoService.encodePublicKey(kp.getPublic());
        String encodedPrivateKey = cryptoService.encodePrivateKey(kp.getPrivate());

        Voter admin = Voter.builder()
                .fullName(request.getFullName())
                .email(request.getEmail())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .publicKey(encodedPublicKey)
                .role(Role.ADMIN)
                .isRegistered(true)
                .build();

        Voter saved = voterRepository.save(admin);
        log.info("Admin created: {} ({})", saved.getEmail(), saved.getVoterId());

        return RegisterResponse.builder()
                .voterId(saved.getVoterId())
                .email(saved.getEmail())
                .fullName(saved.getFullName())
                .role(saved.getRole())
                .publicKey(encodedPublicKey)
                .privateKey(encodedPrivateKey)
                .message("Admin account created. Store the private key — it will NOT be shown again.")
                .build();
    }

    // ── Login (shared by VOTER and ADMIN) ────────────────────────────────────

    /**
     * Authenticates any user (VOTER or ADMIN) and returns a JWT.
     * The JWT carries the role in its authorities, so Spring Security
     * enforces ADMIN-only routes automatically.
     */
    public LoginResponse login(LoginRequest request) {
        // Throws BadCredentialsException on wrong password — caught by GlobalExceptionHandler
        authManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword())
        );

        Voter voter = voterRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new RuntimeException("User not found after authentication"));

        UserDetails userDetails = User.withUsername(voter.getEmail())
                .password(voter.getPasswordHash())
                .roles(voter.getRole().name())
                .build();

        String token = jwtService.generateToken(userDetails);

        return LoginResponse.builder()
                .token(token)
                .tokenType("Bearer")
                .voterId(voter.getVoterId())
                .email(voter.getEmail())
                .fullName(voter.getFullName())
                .role(voter.getRole())
                .build();
    }
}