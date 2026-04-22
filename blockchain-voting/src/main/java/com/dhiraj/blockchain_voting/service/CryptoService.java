package com.dhiraj.blockchain_voting.service;

import lombok.extern.slf4j.Slf4j;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * CryptoService is the cryptographic foundation of the entire platform.
 *
 * Responsibilities:
 *  - SHA-256 hashing (used by BlockchainService for block hashes)
 *  - RSA-2048 key pair generation (issued to each voter on registration)
 *  - Digital signature creation and verification (each vote is signed by the voter's private key)
 *
 * Why RSA-2048?
 *  Strong enough for this use case, widely supported, and integrates cleanly
 *  with Java Security + Bouncy Castle without needing a full elliptic curve setup.
 */
@Slf4j
@Service
public class CryptoService {

    static {
        // Register Bouncy Castle as a JCA provider once at class load
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }

    private static final String ALGORITHM     = "RSA";
    private static final String SIGN_ALGO     = "SHA256withRSA";
    private static final String BC_PROVIDER   = BouncyCastleProvider.PROVIDER_NAME;
    private static final int    KEY_SIZE      = 2048;

    // -----------------------------------------------------------------------
    // Hashing
    // -----------------------------------------------------------------------

    /**
     * Computes a hex-encoded SHA-256 hash of the input string.
     * Used by BlockchainService to build each block's currentHash.
     */
    public String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return bytesToHex(hashBytes);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }

    // -----------------------------------------------------------------------
    // Key pair generation
    // -----------------------------------------------------------------------

    /**
     * Generates a fresh RSA-2048 key pair.
     * Called once per voter registration. The public key is stored in the DB;
     * the private key is returned to the voter and NEVER stored server-side.
     */
    public KeyPair generateKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance(ALGORITHM, BC_PROVIDER);
            generator.initialize(KEY_SIZE, new SecureRandom());
            return generator.generateKeyPair();
        } catch (Exception e) {
            throw new RuntimeException("Failed to generate RSA key pair", e);
        }
    }

    /**
     * Encodes a public key to a Base64 string for storage in the DB.
     */
    public String encodePublicKey(PublicKey publicKey) {
        return Base64.getEncoder().encodeToString(publicKey.getEncoded());
    }

    /**
     * Encodes a private key to a Base64 string to hand back to the voter.
     * This is done exactly once and then discarded on the server.
     */
    public String encodePrivateKey(PrivateKey privateKey) {
        return Base64.getEncoder().encodeToString(privateKey.getEncoded());
    }

    /**
     * Reconstructs a PublicKey from its Base64-encoded form.
     * Used during vote signature verification.
     */
    public PublicKey decodePublicKey(String base64PublicKey) {
        try {
            byte[] keyBytes = Base64.getDecoder().decode(base64PublicKey);
            X509EncodedKeySpec spec = new X509EncodedKeySpec(keyBytes);
            KeyFactory factory = KeyFactory.getInstance(ALGORITHM, BC_PROVIDER);
            return factory.generatePublic(spec);
        } catch (Exception e) {
            throw new RuntimeException("Failed to decode public key", e);
        }
    }

    /**
     * Reconstructs a PrivateKey from its Base64-encoded form.
     * Used in tests and in the vote-signing utility; not used at runtime on the server.
     */
    public PrivateKey decodePrivateKey(String base64PrivateKey) {
        try {
            byte[] keyBytes = Base64.getDecoder().decode(base64PrivateKey);
            PKCS8EncodedKeySpec spec = new PKCS8EncodedKeySpec(keyBytes);
            KeyFactory factory = KeyFactory.getInstance(ALGORITHM, BC_PROVIDER);
            return factory.generatePrivate(spec);
        } catch (Exception e) {
            throw new RuntimeException("Failed to decode private key", e);
        }
    }

    // -----------------------------------------------------------------------
    // Digital signatures
    // -----------------------------------------------------------------------

    /**
     * Signs the given data using the voter's RSA private key.
     * The client calls this before submitting a vote.
     * data = voterId + ":" + electionId + ":" + candidateId
     */
    public String sign(String data, PrivateKey privateKey) {
        try {
            Signature sig = Signature.getInstance(SIGN_ALGO, BC_PROVIDER);
            sig.initSign(privateKey);
            sig.update(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(sig.sign());
        } catch (Exception e) {
            throw new RuntimeException("Failed to sign data", e);
        }
    }

    /**
     * Verifies a signature against the original data and the voter's stored public key.
     * Returns true only if the signature is authentic — i.e., was made with the matching private key.
     */
    public boolean verify(String data, String base64Signature, PublicKey publicKey) {
        try {
            Signature sig = Signature.getInstance(SIGN_ALGO, BC_PROVIDER);
            sig.initVerify(publicKey);
            sig.update(data.getBytes(StandardCharsets.UTF_8));
            byte[] signatureBytes = Base64.getDecoder().decode(base64Signature);
            return sig.verify(signatureBytes);
        } catch (Exception e) {
            log.warn("Signature verification failed: {}", e.getMessage());
            return false;
        }
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}