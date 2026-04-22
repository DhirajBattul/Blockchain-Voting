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

    @Value("${app.admin.password:Admin@1234}")
    private String adminPassword;

    @Value("${app.admin.name:System Administrator}")
    private String adminName;

    @Override
    public void run(ApplicationArguments args) {
        seedAdmin();
        initValidator();
        blockchainService.initializeChain();
    }

    // ── Step 1: admin bootstrap ──────────────────────────────────────────────

    private void seedAdmin() {
        if (voterRepository.existsByRole(Role.ADMIN)) {
            log.info("Admin account already exists — skipping seed");
            return;
        }

        log.info("No admin found — seeding default admin ({})", adminEmail);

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

        log.warn("=============================================================");
        log.warn("  DEFAULT ADMIN CREATED");
        log.warn("  Email    : {}", adminEmail);
        log.warn("  Password : {}", adminPassword);
        log.warn("  CHANGE THIS PASSWORD before deploying to production!");
        log.warn("=============================================================");
    }

    // ── Step 2: validator key-pair ───────────────────────────────────────────

    private void initValidator() {
        List<Validator> validators = validatorRepository.findByIsActiveTrue();

        if (validators.isEmpty()) {
            // ── FIRST BOOT: generate key pair and persist encrypted private key ──
            log.info("No validator found — generating key pair for the first time");

            ValidatorKeyStore.GeneratedKeys keys = validatorKeyStore.generateAndStore();

            // Register validator: public key (plaintext) + encrypted private key
            consensusService.registerValidator(
                    "System Validator Node 1",
                    keys.encodedPublicKey(),
                    keys.encryptedPrivateKey()
            );

            log.info("Validator registered. Private key encrypted and persisted.");
            log.info("This key pair will be used for ALL future blocks — never overwritten.");

        } else {
            // ── SUBSEQUENT RESTART: load and decrypt the existing key pair ──────
            Validator existing = validators.get(0);

            log.info("Validator found — loading existing key pair from storage (id: {})",
                    existing.getValidatorId());

            // Decrypt the private key from DB using the AES key in properties
            // The public key is loaded too so ValidatorKeyStore.publicKey is live
            validatorKeyStore.loadFromStorage(
                    existing.getPublicKey(),
                    existing.getEncryptedPrivateKey()
            );

            // PUBLIC KEY IS NOT UPDATED — same key pair forever
            // All blocks signed in previous sessions remain verifiable
            log.info("Key pair loaded successfully. Chain integrity preserved.");
        }
    }
}