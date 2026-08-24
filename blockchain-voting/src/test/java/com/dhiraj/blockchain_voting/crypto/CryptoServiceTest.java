package com.dhiraj.blockchain_voting.crypto;

import com.dhiraj.blockchain_voting.service.CryptoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.Base64;

import static org.assertj.core.api.Assertions.*;

/**
 * Pure unit tests for CryptoService.
 * No Spring context — instantiated directly.
 * These tests prove the cryptographic foundation works correctly
 * before anything else is tested.
 */
@DisplayName("CryptoService")
class CryptoServiceTest {

    private CryptoService cryptoService;

    @BeforeEach
    void setUp() {
        cryptoService = new CryptoService();
    }

    // ── SHA-256 ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("SHA-256 hashing")
    class Sha256Tests {

        @Test
        @DisplayName("same input always produces same hash")
        void sameInputSameHash() {
            String hash1 = cryptoService.sha256("hello");
            String hash2 = cryptoService.sha256("hello");
            assertThat(hash1).isEqualTo(hash2);
        }

        @Test
        @DisplayName("different input produces different hash")
        void differentInputDifferentHash() {
            String hash1 = cryptoService.sha256("hello");
            String hash2 = cryptoService.sha256("hello!");
            assertThat(hash1).isNotEqualTo(hash2);
        }

        @Test
        @DisplayName("hash is 64 hex characters (256 bits)")
        void hashIs64Chars() {
            String hash = cryptoService.sha256("test");
            assertThat(hash).hasSize(64)
                    .matches("[a-f0-9]+");
        }

        @Test
        @DisplayName("known value — SHA-256 of empty string")
        void knownValue() {
            // SHA-256("") = e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855
            String hash = cryptoService.sha256("");
            assertThat(hash)
                    .isEqualTo("e3b0c44298fc1c149afbf4c8996fb924" +
                               "27ae41e4649b934ca495991b7852b855");
        }

        @Test
        @DisplayName("even one character change completely changes hash (avalanche effect)")
        void avalancheEffect() {
            String hash1 = cryptoService.sha256("blockchain-vote-1");
            String hash2 = cryptoService.sha256("blockchain-vote-2");
            // They should share very few characters — avalanche effect
            long sameChars = 0;
            for (int i = 0; i < hash1.length(); i++) {
                if (hash1.charAt(i) == hash2.charAt(i)) sameChars++;
            }
            // Statistically expect ~4/64 chars to match by chance — far less than 32
            assertThat(sameChars).isLessThan(32);
        }
    }

    // ── RSA Key generation ───────────────────────────────────────────────────

    @Nested
    @DisplayName("RSA key generation")
    class KeyGenerationTests {

        @Test
        @DisplayName("generates a key pair without throwing")
        void generatesKeyPair() {
            assertThatNoException().isThrownBy(() -> cryptoService.generateKeyPair());
        }

        @Test
        @DisplayName("private key is RSA-2048 (PKCS8 encoded = ~1218 raw bytes)")
        void privateKeyIs2048Bit() {
            KeyPair kp = cryptoService.generateKeyPair();
            byte[] encoded = kp.getPrivate().getEncoded();
            // PKCS8 encoded RSA-2048 = 1214–1220 bytes
            assertThat(encoded.length).isBetween(1214, 1220);
        }

        @Test
        @DisplayName("public key is RSA-2048 (X509 encoded = 294 bytes)")
        void publicKeyIs2048Bit() {
            KeyPair kp = cryptoService.generateKeyPair();
            byte[] encoded = kp.getPublic().getEncoded();
            // X509 encoded RSA-2048 public key = exactly 294 bytes
            assertThat(encoded.length).isEqualTo(294);
        }

        @Test
        @DisplayName("every generated key pair is unique")
        void eachKeyPairIsUnique() {
            KeyPair kp1 = cryptoService.generateKeyPair();
            KeyPair kp2 = cryptoService.generateKeyPair();
            String pub1 = cryptoService.encodePublicKey(kp1.getPublic());
            String pub2 = cryptoService.encodePublicKey(kp2.getPublic());
            assertThat(pub1).isNotEqualTo(pub2);
        }

        @Test
        @DisplayName("encoded public key is valid Base64")
        void publicKeyIsValidBase64() {
            KeyPair kp = cryptoService.generateKeyPair();
            String encoded = cryptoService.encodePublicKey(kp.getPublic());
            assertThatNoException().isThrownBy(
                () -> Base64.getDecoder().decode(encoded)
            );
        }

        @Test
        @DisplayName("public key can be decoded back to original")
        void publicKeyRoundTrip() {
            KeyPair kp = cryptoService.generateKeyPair();
            String encoded = cryptoService.encodePublicKey(kp.getPublic());
            PublicKey decoded = cryptoService.decodePublicKey(encoded);
            assertThat(decoded.getEncoded())
                    .isEqualTo(kp.getPublic().getEncoded());
        }

        @Test
        @DisplayName("private key can be decoded back to original")
        void privateKeyRoundTrip() {
            KeyPair kp = cryptoService.generateKeyPair();
            String encoded = cryptoService.encodePrivateKey(kp.getPrivate());
            PrivateKey decoded = cryptoService.decodePrivateKey(encoded);
            assertThat(decoded.getEncoded())
                    .isEqualTo(kp.getPrivate().getEncoded());
        }
    }

    // ── RSA Signatures ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("RSA digital signatures")
    class SignatureTests {

        private KeyPair keyPair;

        @BeforeEach
        void generateKeys() {
            keyPair = cryptoService.generateKeyPair();
        }

        @Test
        @DisplayName("valid signature verifies successfully")
        void validSignatureVerifies() {
            String payload = "voter-uuid:election-uuid:candidate-uuid";
            String signature = cryptoService.sign(payload, keyPair.getPrivate());

            boolean result = cryptoService.verify(
                payload, signature, keyPair.getPublic()
            );
            assertThat(result).isTrue();
        }

        @Test
        @DisplayName("modified payload fails verification")
        void modifiedPayloadFails() {
            String payload = "voter-uuid:election-uuid:candidate-uuid";
            String signature = cryptoService.sign(payload, keyPair.getPrivate());

            // Attacker changes the candidateId
            boolean result = cryptoService.verify(
                "voter-uuid:election-uuid:DIFFERENT-candidate",
                signature,
                keyPair.getPublic()
            );
            assertThat(result).isFalse();
        }

        @Test
        @DisplayName("wrong public key fails verification")
        void wrongPublicKeyFails() {
            String payload = "voter-uuid:election-uuid:candidate-uuid";
            String signature = cryptoService.sign(payload, keyPair.getPrivate());

            // Different voter's public key
            KeyPair otherKeyPair = cryptoService.generateKeyPair();
            boolean result = cryptoService.verify(
                payload, signature, otherKeyPair.getPublic()
            );
            assertThat(result).isFalse();
        }

        @Test
        @DisplayName("tampered signature fails verification")
        void tamperedSignatureFails() {
            String payload = "voter-uuid:election-uuid:candidate-uuid";
            String signature = cryptoService.sign(payload, keyPair.getPrivate());

            // Flip one byte in the signature
            byte[] sigBytes = Base64.getDecoder().decode(signature);
            sigBytes[0] ^= 0xFF;
            String tampered = Base64.getEncoder().encodeToString(sigBytes);

            boolean result = cryptoService.verify(
                payload, tampered, keyPair.getPublic()
            );
            assertThat(result).isFalse();
        }

        @Test
        @DisplayName("empty string payload signs and verifies")
        void emptyPayload() {
            String signature = cryptoService.sign("", keyPair.getPrivate());
            assertThat(cryptoService.verify("", signature, keyPair.getPublic()))
                    .isTrue();
        }

        @Test
        @DisplayName("signature is Base64 and non-empty")
        void signatureFormat() {
            String sig = cryptoService.sign("test", keyPair.getPrivate());
            assertThat(sig).isNotBlank();
            assertThatNoException().isThrownBy(
                () -> Base64.getDecoder().decode(sig)
            );
        }

        @Test
        @DisplayName("two signatures of same payload with same key are both valid")
        void deterministicVerification() {
            // RSA-PKCS1v1.5 signatures are deterministic — same input = same output
            String payload = "test-payload";
            String sig1 = cryptoService.sign(payload, keyPair.getPrivate());
            String sig2 = cryptoService.sign(payload, keyPair.getPrivate());
            assertThat(sig1).isEqualTo(sig2);
        }
    }
}