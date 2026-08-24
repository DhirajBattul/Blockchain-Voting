package com.dhiraj.blockchain_voting.config;

import com.dhiraj.blockchain_voting.entity.Validator;
import com.dhiraj.blockchain_voting.entity.Voter;
import com.dhiraj.blockchain_voting.enums.Role;
import com.dhiraj.blockchain_voting.repository.ValidatorRepository;
import com.dhiraj.blockchain_voting.repository.VoterRepository;
import com.dhiraj.blockchain_voting.security.ValidatorKeyStore;
import com.dhiraj.blockchain_voting.service.BlockchainService;
import com.dhiraj.blockchain_voting.service.ConsensusService;
import com.dhiraj.blockchain_voting.service.CryptoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.security.KeyPair;
import java.util.List;
import java.util.Set;

/**
 * AppConfig bootstraps the application on every startup in this order:
 *
 *   1. Admin seeding        — creates default admin if none exists
 *   2. Validator key init   — generates key ONCE on first boot, loads from DB on restarts
 *   3. Genesis block        — creates and signs genesis block if chain is empty
 *
 * ── Validator key lifecycle ────────────────────────────────────────────────
 *
 *   FIRST BOOT (no validator row in DB):
 *     - Generate RSA-2048 key pair
 *     - Encrypt private key with AES-256-GCM using app.validator.encryption-key
 *     - Store: publicKey (plaintext) + encryptedPrivateKey in validators table
 *     - Load privateKey into ValidatorKeyStore memory
 *
 *   EVERY SUBSEQUENT RESTART (validator row exists):
 *     - Load publicKey + encryptedPrivateKey from DB
 *     - Decrypt privateKey using app.validator.encryption-key
 *     - Load privateKey into ValidatorKeyStore memory
 *     - PUBLIC KEY IS NEVER CHANGED — all old block signatures remain verifiable
 *
 *   This eliminates the "cryptographic time bomb" where a restart would
 *   generate a new key pair and break verification of all existing blocks.
 */

@Slf4j
@Component
@RequiredArgsConstructor
public class AppConfig implements ApplicationRunner {

    private final VoterRepository     voterRepository;
    private final ValidatorRepository validatorRepository;
    private final BlockchainService   blockchainService;
    private final ConsensusService    consensusService;
    private final ValidatorKeyStore   validatorKeyStore;
    private final CryptoService       cryptoService;
    private final PasswordEncoder     passwordEncoder;

    @Value("${app.admin.email:admin@blockvote.com}")
    private String adminEmail;

    @Value("${app.admin.password:changeme}")
    private String adminPassword;

    @Value("${app.admin.name:System Administrator}")
    private String adminName;

    @Value("${app.jwt.secret:changeme}")
    private String jwtSecret;

    @Value("${app.validator.encryption-key:changeme}")
    private String validatorKey;

    /**
     * Placeholder values that signal misconfiguration.
     * Application must not start with any of these.
     */
    private static final Set<String> UNSAFE_VALUES = Set.of(
            "changeme", "changeme-replace-in-local-properties", "", "secret", "password"
    );

    @Override
    public void run(ApplicationArguments args) {
        validateSecrets();   // must be first — fail fast before any DB work
        seedAdmin();
        initValidator();
        blockchainService.initializeChain();
    }

    // ── Fix #2 / #17: Fail fast on placeholder secrets ─────────────────────

    /**
     * Validates that all required secrets have been properly configured.
     *
     * Rationale: A missing or default secret is a silent security hole.
     * It is far better to fail loudly at startup than to run in production
     * with a predictable admin password or a trivially-breakable JWT secret.
     *
     * In dev: set real values in application-local.properties (gitignored).
     * In prod: set via environment variables (ADMIN_PASSWORD, JWT_SECRET, VALIDATOR_KEY).
     */
    private void validateSecrets() {
        if (UNSAFE_VALUES.contains(adminPassword.trim())) {
            throw new IllegalStateException(
                "STARTUP FAILED: app.admin.password is a placeholder. " +
                "Set ADMIN_PASSWORD env var or add a real value to application-local.properties."
            );
        }
        if (UNSAFE_VALUES.contains(jwtSecret.trim()) || jwtSecret.length() < 32) {
            throw new IllegalStateException(
                "STARTUP FAILED: app.jwt.secret is missing or too short (minimum 32 characters). " +
                "Set JWT_SECRET env var or add to application-local.properties."
            );
        }
        if (UNSAFE_VALUES.contains(validatorKey.trim()) || validatorKey.length() != 64) {
            throw new IllegalStateException(
                "STARTUP FAILED: app.validator.encryption-key must be a 64-character hex string. " +
                "Generate one with: openssl rand -hex 32"
            );
        }
        log.info("Secret validation passed — all required secrets are configured.");
    }

    // ── Step 1: admin bootstrap ──────────────────────────────────────────────

    private void seedAdmin() {
        if (voterRepository.existsByRole(Role.ADMIN)) {
            log.info("Admin account already exists — skipping seed");
            return;
        }

        log.info("No admin found — seeding admin account for email: {}", adminEmail);

        KeyPair kp = cryptoService.generateKeyPair();
        Voter admin = Voter.builder()
                .fullName(adminName)
                .email(adminEmail)
                .passwordHash(passwordEncoder.encode(adminPassword))
                .publicKey(cryptoService.encodePublicKey(kp.getPublic()))
                .role(Role.ADMIN)
                .isRegistered(true)
                .build();

        voterRepository.save(admin);

        // Fix #1: NEVER log the actual password — only log the email
        // The password is known to whoever configured ADMIN_PASSWORD
        log.warn("=============================================================");
        log.warn("  DEFAULT ADMIN CREATED");
        log.warn("  Email    : {}", adminEmail);
        log.warn("  Password : [configured via ADMIN_PASSWORD — not logged]");
        log.warn("=============================================================");
    }

    // ── Step 2: validator key-pair ───────────────────────────────────────────

    private void initValidator() {
        List<Validator> validators = validatorRepository.findByIsActiveTrue();

        if (validators.isEmpty()) {
            log.info("No validator found — generating RSA key pair for the first time");
            ValidatorKeyStore.GeneratedKeys keys = validatorKeyStore.generateAndStore();
            consensusService.registerValidator(
                    "System Validator Node 1",
                    keys.encodedPublicKey(),
                    keys.encryptedPrivateKey()
            );
            log.info("Validator registered. Private key AES-encrypted and persisted.");
            log.info("This key pair will be reused on all future restarts — never overwritten.");
        } else {
            Validator existing = validators.get(0);
            log.info("Validator found — loading existing key pair from storage (id: {})",
                    existing.getValidatorId());
            validatorKeyStore.loadFromStorage(
                    existing.getPublicKey(),
                    existing.getEncryptedPrivateKey()
            );
            log.info("Key pair decrypted and loaded. Chain integrity preserved.");
        }
    }
}