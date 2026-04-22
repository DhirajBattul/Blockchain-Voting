package com.dhiraj.blockchain_voting.service;

import com.dhiraj.blockchain_voting.entity.Block;
import com.dhiraj.blockchain_voting.entity.Validator;
import com.dhiraj.blockchain_voting.exception.ConsensusException;
import com.dhiraj.blockchain_voting.repository.ValidatorRepository;
import com.dhiraj.blockchain_voting.security.ValidatorKeyStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.security.PublicKey;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ConsensusService {

    private final ValidatorRepository validatorRepository;
    private final ValidatorKeyStore   validatorKeyStore;
    private final CryptoService       cryptoService;

    // ── Signing ──────────────────────────────────────────────────────────────

    public ApprovalResult signBlock(String blockHash) {
        if (!validatorKeyStore.isInitialized()) {
            throw new ConsensusException(
                "Validator key store is not initialised. Cannot sign block.");
        }

        List<Validator> active = validatorRepository.findByIsActiveTrue();
        if (active.isEmpty()) {
            throw new ConsensusException(
                "No active validators registered. Cannot reach consensus.");
        }

        Validator authority = active.get(0);
        String signature = cryptoService.sign(blockHash, validatorKeyStore.getPrivateKey());

        log.info("Block signed by validator '{}' ({})",
                authority.getName(), authority.getValidatorId());

        return new ApprovalResult(authority.getValidatorId(), signature);
    }

    // ── Verification ─────────────────────────────────────────────────────────

    public boolean verifyBlockSignature(Block block) {
        if (block.getValidatorId() == null || block.getValidatorSignature() == null) {
            log.warn("Block #{} missing validator_id or signature", block.getBlockIndex());
            return false;
        }

        return validatorRepository.findById(block.getValidatorId())
                .map(validator -> {
                    try {
                        PublicKey publicKey = cryptoService.decodePublicKey(validator.getPublicKey());
                        boolean valid = cryptoService.verify(
                                block.getCurrentHash(),
                                block.getValidatorSignature(),
                                publicKey
                        );
                        if (!valid) {
                            log.error("INVALID SIGNATURE — block #{}, validator {}",
                                    block.getBlockIndex(), validator.getValidatorId());
                        }
                        return valid;
                    } catch (Exception e) {
                        log.error("Signature check error on block #{}: {}",
                                block.getBlockIndex(), e.getMessage());
                        return false;
                    }
                })
                .orElseGet(() -> {
                    log.error("Block #{} references unknown validator_id {}",
                            block.getBlockIndex(), block.getValidatorId());
                    return false;
                });
    }

    // ── Admin helpers ─────────────────────────────────────────────────────────

    /**
     * Registers a new validator with its public key and AES-encrypted private key.
     * Both are stored in the DB. The private key is encrypted — never plaintext.
     */
    public Validator registerValidator(String name, String publicKey, String encryptedPrivateKey) {
        Validator v = Validator.builder()
                .name(name)
                .publicKey(publicKey)
                .encryptedPrivateKey(encryptedPrivateKey)
                .isActive(true)
                .build();
        Validator saved = validatorRepository.save(v);
        log.info("Validator '{}' registered — id: {}", name, saved.getValidatorId());
        return saved;
    }

    public List<Validator> getAllActiveValidators() {
        return validatorRepository.findByIsActiveTrue();
    }

    public int getActiveValidatorCount() {
        return validatorRepository.findByIsActiveTrue().size();
    }

    public UUID getDefaultValidatorId() {
        return validatorRepository.findByIsActiveTrue()
                .stream()
                .findFirst()
                .map(Validator::getValidatorId)
                .orElseThrow(() -> new ConsensusException("No active validator found"));
    }

    public record ApprovalResult(UUID validatorId, String signature) {}
}