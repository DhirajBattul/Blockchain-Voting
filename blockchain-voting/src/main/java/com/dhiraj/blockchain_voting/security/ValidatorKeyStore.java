package com.dhiraj.blockchain_voting.security;

import com.dhiraj.blockchain_voting.service.CryptoService;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * ValidatorKeyStore manages the validator's RSA-2048 key pair.
 *
 * ── The problem it solves ──────────────────────────────────────────────────
 *
 * A naive implementation generates a new key pair on every startup and
 * overwrites the public key in the DB. This is a "cryptographic time bomb":
 *
 *   Day 1: App starts → Key Pair A generated → Block #1 signed with Private A
 *   Day 2: App restarts → Key Pair B generated → Public Key B written to DB
 *   Day 2: AuditService verifies Block #1 using Public Key B → FAILS
 *   Result: entire blockchain is permanently broken after first restart
 *
 * ── The fix ───────────────────────────────────────────────────────────────
 *
 * The private key is generated ONCE, encrypted with AES-256-GCM, and stored
 * in the validators table (encrypted_private_key column).
 *
 * On every restart:
 *   1. Load encrypted_private_key from DB
 *   2. Decrypt it using app.validator.encryption-key from application.properties
 *   3. Load the PrivateKey into memory
 *
 * The same key pair is used for the entire lifetime of the validator node.
 * Blocks signed years ago can still be verified because the public key in
 * the DB never changes.
 *
 * ── AES-256-GCM encryption ────────────────────────────────────────────────
 *
 * - AES-256-GCM is authenticated encryption — it detects tampering
 * - A fresh random 12-byte IV is used for each encryption
 * - Stored format: Base64(iv) + ":" + Base64(ciphertext)
 * - The encryption key is a 64-char hex string in application.properties
 *   (32 bytes = 256 bits when decoded from hex)
 *
 * ── Key rotation (future) ─────────────────────────────────────────────────
 *
 * To rotate the validator key:
 *   1. Delete the validator row from the DB
 *   2. Restart the app — a new key pair is generated and stored
 *   3. Old blocks retain their old validator_id which points to a
 *      now-deleted row — those blocks will fail audit (expected behaviour,
 *      because the authority that signed them no longer exists)
 *   4. Only do this if you are intentionally retiring a validator
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ValidatorKeyStore {

    private final CryptoService cryptoService;

    @Value("${app.validator.encryption-key}")
    private String hexEncryptionKey;

    private static final String AES_ALGO      = "AES/GCM/NoPadding";
    private static final int    GCM_IV_LENGTH  = 12;
    private static final int    GCM_TAG_BITS   = 128;

    @Getter private PrivateKey privateKey;
    @Getter private PublicKey  publicKey;

    // ── Called on first boot (no validator row exists yet) ───────────────────

    /**
     * Generates a fresh RSA-2048 key pair.
     * Returns both keys so AppConfig can:
     *   - Store publicKey in the DB (plaintext)
     *   - Store encryptPrivateKey(privateKey) in the DB (encrypted)
     *   - Keep privateKey in memory for signing
     */
    public GeneratedKeys generateAndStore() {
        KeyPair kp = cryptoService.generateKeyPair();
        this.privateKey = kp.getPrivate();
        this.publicKey  = kp.getPublic();

        String encodedPublic    = cryptoService.encodePublicKey(kp.getPublic());
        String encryptedPrivate = encryptPrivateKey(kp.getPrivate());

        log.info("ValidatorKeyStore: new RSA-2048 key pair generated and encrypted for storage");
        return new GeneratedKeys(encodedPublic, encryptedPrivate);
    }

    // ── Called on every subsequent restart (validator row already exists) ────

    /**
     * Loads and decrypts the private key from its stored encrypted form.
     * Also reconstructs the public key from the stored Base64 form.
     * After this call, privateKey and publicKey are live in memory.
     */
    public void loadFromStorage(String storedPublicKey, String storedEncryptedPrivateKey) {
        this.publicKey  = cryptoService.decodePublicKey(storedPublicKey);
        this.privateKey = decryptPrivateKey(storedEncryptedPrivateKey);
        log.info("ValidatorKeyStore: key pair loaded from storage and decrypted successfully");
    }

    public boolean isInitialized() {
        return privateKey != null && publicKey != null;
    }

    // ── AES-256-GCM encryption / decryption ──────────────────────────────────

    /**
     * Encrypts the private key bytes using AES-256-GCM.
     * A fresh random IV is generated for each encryption.
     * Output format: Base64(iv) + ":" + Base64(ciphertext)
     */
    public String encryptPrivateKey(PrivateKey pk) {
        try {
            byte[] iv = new byte[GCM_IV_LENGTH];
            new SecureRandom().nextBytes(iv);

            Cipher cipher = Cipher.getInstance(AES_ALGO);
            cipher.init(Cipher.ENCRYPT_MODE, buildAesKey(), new GCMParameterSpec(GCM_TAG_BITS, iv));

            byte[] ciphertext = cipher.doFinal(pk.getEncoded());

            return Base64.getEncoder().encodeToString(iv)
                    + ":"
                    + Base64.getEncoder().encodeToString(ciphertext);
        } catch (Exception e) {
            throw new RuntimeException("Failed to encrypt validator private key", e);
        }
    }

    /**
     * Decrypts the stored encrypted private key back to a PrivateKey object.
     * Expects format: Base64(iv) + ":" + Base64(ciphertext)
     */
    private PrivateKey decryptPrivateKey(String encryptedValue) {
        try {
            String[] parts = encryptedValue.split(":");
            if (parts.length != 2) {
                throw new IllegalArgumentException(
                    "Invalid encrypted key format — expected Base64(iv):Base64(ciphertext)");
            }

            byte[] iv         = Base64.getDecoder().decode(parts[0]);
            byte[] ciphertext = Base64.getDecoder().decode(parts[1]);

            Cipher cipher = Cipher.getInstance(AES_ALGO);
            cipher.init(Cipher.DECRYPT_MODE, buildAesKey(), new GCMParameterSpec(GCM_TAG_BITS, iv));

            byte[] decrypted = cipher.doFinal(ciphertext);
            return cryptoService.decodePrivateKey(Base64.getEncoder().encodeToString(decrypted));
        } catch (Exception e) {
            throw new RuntimeException(
                "Failed to decrypt validator private key. " +
                "If app.validator.encryption-key changed since the key was stored, " +
                "delete the validator row and restart to generate a new key pair.", e);
        }
    }

    /**
     * Builds the AES-256 SecretKey from the 64-char hex string in properties.
     * 64 hex chars = 32 bytes = 256 bits.
     */
    private SecretKey buildAesKey() {
        if (hexEncryptionKey == null || hexEncryptionKey.length() != 64) {
            throw new IllegalStateException(
                "app.validator.encryption-key must be a 64-character hex string (256-bit AES key). " +
                "Generate one with: openssl rand -hex 32");
        }
        byte[] keyBytes = hexToBytes(hexEncryptionKey);
        return new SecretKeySpec(keyBytes, "AES");
    }

    private byte[] hexToBytes(String hex) {
        int len = hex.length();
        byte[] data = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            data[i / 2] = (byte) ((Character.digit(hex.charAt(i), 16) << 4)
                                 + Character.digit(hex.charAt(i + 1), 16));
        }
        return data;
    }

    // ── Result carrier ───────────────────────────────────────────────────────

    /** Carries both encoded public key and encrypted private key out of generateAndStore() */
    public record GeneratedKeys(String encodedPublicKey, String encryptedPrivateKey) {}
}