package com.dhiraj.blockchain_voting.service;

import com.dhiraj.blockchain_voting.entity.Block;
import com.dhiraj.blockchain_voting.repository.BlockRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * BlockchainService — pure PoA chain management. No mining, no nonce.
 *
 * The chain's tamper-evidence comes from TWO interlocking guarantees:
 *
 *   1. HASH CHAIN — each block's currentHash commits to its own content
 *      plus the previous block's hash. Altering any past block cascades
 *      a hash mismatch through every block that follows it.
 *
 *   2. VALIDATOR SIGNATURE — the currentHash is signed with the validator's
 *      RSA-2048 private key (held only in memory by ValidatorKeyStore).
 *      Forging a block means forging a signature — impossible without
 *      the private key, regardless of what's in the database.
 *
 * Together these mean:
 *   - You cannot silently modify a block   (hash chain catches it)
 *   - You cannot re-mine a valid replacement (there is no mining — you'd
 *     need the validator's private key to produce a valid signature)
 *   - You cannot insert a fake block and set validator_id to anything
 *     (audit verifies the signature, not just the FK)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BlockchainService {

    private final BlockRepository blockRepository;
    private final CryptoService   cryptoService;
    private final ConsensusService consensusService;

    public static final String GENESIS_PREV_HASH =
            "0000000000000000000000000000000000000000000000000000000000000000";

    // -----------------------------------------------------------------------
    // Initialisation
    // -----------------------------------------------------------------------

    /**
     * Creates and signs the genesis block if the chain is empty.
     * Called once at startup by AppConfig.
     */
    @Transactional
    public void initializeChain() {
        if (blockRepository.count() == 0) {
            log.info("Chain is empty — creating genesis block");

            Block genesis = Block.builder()
                    .blockIndex(0L)
                    .previousHash(GENESIS_PREV_HASH)
                    .voteData("GENESIS")
                    .createdAt(LocalDateTime.now())
                    .build();

            String hash = computeHash(genesis);
            genesis.setCurrentHash(hash);

            // Genesis block is also signed by the validator — same guarantee applies
            ConsensusService.ApprovalResult approval = consensusService.signBlock(hash);
            genesis.setValidatorId(approval.validatorId());
            genesis.setValidatorSignature(approval.signature());

            blockRepository.save(genesis);
            log.info("Genesis block created. Hash: {}", genesis.getCurrentHash());
        }
    }

    // -----------------------------------------------------------------------
    // Appending a vote block
    // -----------------------------------------------------------------------

    /**
     * Seals a vote into a new block and appends it to the chain.
     *
     * Steps:
     *   1. Fetch the current chain tip (latest block)
     *   2. Build a candidate Block with index = tip.index + 1
     *   3. Compute currentHash = SHA-256(index | prevHash | voteData | timestamp)
     *   4. Ask ConsensusService to sign the hash → validator signs with private key
     *   5. Store validatorId + signature on the block
     *   6. Persist
     *
     * @param voteDataJson  JSON of the sealed vote (never changes after this point)
     * @return              The persisted Block
     */
    @Transactional
    public Block appendBlock(String voteDataJson) {
        Block latest = getLatestBlock();

        Block candidate = Block.builder()
                .blockIndex(latest.getBlockIndex() + 1)
                .previousHash(latest.getCurrentHash())
                .voteData(voteDataJson)
                .createdAt(LocalDateTime.now())
                .build();

        // Step 3: deterministic hash — no nonce, no loop
        String hash = computeHash(candidate);
        candidate.setCurrentHash(hash);

        // Step 4-5: validator signs the hash with its private key
        ConsensusService.ApprovalResult approval = consensusService.signBlock(hash);
        candidate.setValidatorId(approval.validatorId());
        candidate.setValidatorSignature(approval.signature());

        Block saved = blockRepository.save(candidate);
        log.info("Block #{} appended. Hash: {}", saved.getBlockIndex(), saved.getCurrentHash());
        return saved;
    }

    // -----------------------------------------------------------------------
    // Audit / chain validation
    // -----------------------------------------------------------------------

    /**
     * Full chain audit — two checks per block:
     *
     *   A) Hash integrity: recompute currentHash from raw fields and compare.
     *      Catches any direct DB modification of block content.
     *
     *   B) Validator signature: cryptographically verify validatorSignature
     *      against currentHash using the validator's stored public key.
     *      Catches forged/inserted blocks regardless of what validator_id says.
     *
     *   C) Chain linkage (i > 0): block.previousHash == chain[i-1].currentHash.
     *      Catches re-ordering or deletion of blocks.
     *
     * @return true only if ALL blocks pass ALL three checks
     */
    @Transactional(readOnly = true)
    public boolean validateChain() {
        List<Block> chain = blockRepository.findAllByOrderByBlockIndexAsc();

        if (chain.isEmpty()) {
            log.warn("Chain is empty — nothing to validate");
            return false;
        }

        for (int i = 0; i < chain.size(); i++) {
            Block block = chain.get(i);

            // A) Hash integrity
            String recomputed = computeHash(block);
            if (!recomputed.equals(block.getCurrentHash())) {
                log.error("HASH MISMATCH at block #{}: stored={} recomputed={}",
                        block.getBlockIndex(), block.getCurrentHash(), recomputed);
                return false;
            }

            // B) Validator signature
            if (!consensusService.verifyBlockSignature(block)) {
                log.error("SIGNATURE INVALID at block #{}", block.getBlockIndex());
                return false;
            }

            // C) Chain linkage
            if (i > 0 && !block.getPreviousHash().equals(chain.get(i - 1).getCurrentHash())) {
                log.error("CHAIN LINK BROKEN at block #{}: previousHash mismatch",
                        block.getBlockIndex());
                return false;
            }
        }

        log.info("Chain validation passed — {} blocks verified (hash + signature + linkage)",
                chain.size());
        return true;
    }

    // -----------------------------------------------------------------------
    // Hash computation
    // -----------------------------------------------------------------------

    /**
     * Deterministic SHA-256 hash of a block's content fields.
     *
     * Input = blockIndex | previousHash | voteData | createdAt
     *
     * The "|" separator prevents field-boundary collision attacks
     * (e.g., blockIndex="1|prev" would otherwise merge with previousHash).
     * No nonce. The validator's signature provides the authority proof.
     */
    public String computeHash(Block block) {
        String input = block.getBlockIndex()
                + "|" + block.getPreviousHash()
                + "|" + block.getVoteData()
                + "|" + block.getCreatedAt().toString();
        return cryptoService.sha256(input);
    }

    // -----------------------------------------------------------------------
    // Queries
    // -----------------------------------------------------------------------

    public Block getLatestBlock() {
        return blockRepository.findLatestBlock()
                .orElseThrow(() -> new IllegalStateException(
                        "Chain not initialised — genesis block missing"));
    }

    public List<Block> getFullChain() {
        return blockRepository.findAllByOrderByBlockIndexAsc();
    }

    public long getChainLength() {
        return blockRepository.count();
    }
}