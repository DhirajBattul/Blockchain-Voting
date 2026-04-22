package com.dhiraj.blockchain_voting.service;

import com.dhiraj.blockchain_voting.dto.response.AuditResponse;
import com.dhiraj.blockchain_voting.entity.Block;
import com.dhiraj.blockchain_voting.repository.BlockRepository;
import com.dhiraj.blockchain_voting.repository.VoteRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * AuditService — publicly accessible chain verification.
 *
 * Any user (even unauthenticated) can call verifyChain() and get a
 * block-by-block proof that the chain is intact.
 *
 * For each block the audit checks:
 *   A) Hash integrity  — recomputed hash == stored hash (content unchanged)
 *   B) PoA signature   — validator's RSA signature verifies against stored public key
 *   C) Chain linkage   — previousHash == preceding block's currentHash
 *
 * All three must pass for chainValid = true.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditService {

    private final BlockRepository    blockRepository;
    private final VoteRepository     voteRepository;
    private final BlockchainService  blockchainService;
    private final ConsensusService   consensusService;

    @Transactional(readOnly = true)
    public AuditResponse verifyChain() {
        List<Block> chain = blockRepository.findAllByOrderByBlockIndexAsc();
        List<AuditResponse.BlockSummary> summaries = new ArrayList<>();
        boolean chainValid = true;

        for (int i = 0; i < chain.size(); i++) {
            Block block = chain.get(i);

            // A) Hash integrity
            String recomputed = blockchainService.computeHash(block);
            boolean hashOk = recomputed.equals(block.getCurrentHash());

            // B) Validator signature
            boolean sigOk = consensusService.verifyBlockSignature(block);

            // C) Chain linkage (genesis has no predecessor)
            boolean linkOk = (i == 0)
                    || block.getPreviousHash().equals(chain.get(i - 1).getCurrentHash());

            boolean blockValid = hashOk && sigOk && linkOk;
            if (!blockValid) {
                chainValid = false;
                log.warn("Block #{} FAILED audit — hash:{} sig:{} link:{}",
                        block.getBlockIndex(), hashOk, sigOk, linkOk);
            }

            summaries.add(AuditResponse.BlockSummary.builder()
                    .blockId(block.getBlockId())
                    .blockIndex(block.getBlockIndex())
                    .currentHash(block.getCurrentHash())
                    .previousHash(block.getPreviousHash())
                    .validatorId(block.getValidatorId())
                    .createdAt(block.getCreatedAt())
                    .hashValid(blockValid)
                    .build());
        }

        Block latest = chain.isEmpty() ? null : chain.get(chain.size() - 1);
        long totalVotes = Math.max(0, voteRepository.count());

        return AuditResponse.builder()
                .chainValid(chainValid)
                .totalBlocks(chain.size())
                .totalVotes(totalVotes)
                .latestBlockHash(latest != null ? latest.getCurrentHash() : "N/A")
                .verifiedAt(LocalDateTime.now())
                .message(chainValid
                        ? "Chain is intact — all " + chain.size() + " blocks verified"
                        : "CHAIN INTEGRITY FAILURE — tampered blocks detected")
                .blocks(summaries)
                .build();
    }
}