package com.dhiraj.blockchain_voting.blockchain;

import com.dhiraj.blockchain_voting.entity.Block;
import com.dhiraj.blockchain_voting.repository.BlockRepository;
import com.dhiraj.blockchain_voting.service.BlockchainService;
import com.dhiraj.blockchain_voting.service.ConsensusService;
import com.dhiraj.blockchain_voting.service.CryptoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Unit tests for BlockchainService.
 * Uses Mockito — no DB, no Spring context.
 * Tests the hash chain logic in isolation.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("BlockchainService")
class BlockchainServiceTest {

    @Mock private BlockRepository  blockRepository;
    @Mock private CryptoService    cryptoService;
    @Mock private ConsensusService consensusService;

    private BlockchainService blockchainService;

    @BeforeEach
    void setUp() {
        blockchainService = new BlockchainService(
            blockRepository, cryptoService, consensusService
        );
    }

    // ── Hash computation ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("computeHash")
    class ComputeHashTests {

        @Test
        @DisplayName("same block fields always produce same hash")
        void deterministicHash() {
            when(cryptoService.sha256(any())).thenReturn("abc123");

            Block block = buildBlock(1L, "prevHash", "voteData");
            String h1 = blockchainService.computeHash(block);
            String h2 = blockchainService.computeHash(block);

            assertThat(h1).isEqualTo(h2);
        }

        @Test
        @DisplayName("changing voteData changes the hash input")
        void changedVoteDataChangesInput() {
            // We capture what sha256 was called with
            Block block1 = buildBlock(1L, "prevHash", "vote-A");
            Block block2 = buildBlock(1L, "prevHash", "vote-B");

            when(cryptoService.sha256(any())).thenReturn("hash");

            blockchainService.computeHash(block1);
            blockchainService.computeHash(block2);

            // Verify sha256 was called with different inputs
            verify(cryptoService, times(2)).sha256(argThat(input ->
                input.contains("vote-A") || input.contains("vote-B")
            ));
        }

        @Test
        @DisplayName("hash input includes all four fields separated by pipe")
        void hashInputFormat() {
            Block block = buildBlock(5L, "prevHash123", "voteJson");

            when(cryptoService.sha256(any())).thenAnswer(inv -> {
                String input = inv.getArgument(0);
                // Verify the pipe-separated format
                assertThat(input).startsWith("5|prevHash123|voteJson|");
                return "mockhash";
            });

            blockchainService.computeHash(block);
        }
    }

    // ── Chain validation ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("appendBlock")
    class AppendBlockTests {

        @Test
        @DisplayName("new block gets blockIndex = latestBlock.index + 1")
        void blockIndexIncrementsCorrectly() {
            Block latest = buildBlock(15L, "latestPrevHash", "latestVote");
            latest.setCurrentHash("latestHash");

            when(blockRepository.findLatestBlock()).thenReturn(Optional.of(latest));
            when(cryptoService.sha256(any())).thenReturn("newHash");
            when(consensusService.signBlock(any()))
                .thenReturn(new ConsensusService.ApprovalResult(UUID.randomUUID(), "sig"));
            when(blockRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            Block result = blockchainService.appendBlock("newVoteData");

            assertThat(result.getBlockIndex()).isEqualTo(16L);
        }

        @Test
        @DisplayName("new block's previousHash equals latest block's currentHash")
        void previousHashChainLink() {
            Block latest = buildBlock(5L, "prev", "vote");
            latest.setCurrentHash("THE_CURRENT_HASH_OF_BLOCK_5");

            when(blockRepository.findLatestBlock()).thenReturn(Optional.of(latest));
            when(cryptoService.sha256(any())).thenReturn("newHash");
            when(consensusService.signBlock(any()))
                .thenReturn(new ConsensusService.ApprovalResult(UUID.randomUUID(), "sig"));
            when(blockRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            Block result = blockchainService.appendBlock("voteData");

            assertThat(result.getPreviousHash()).isEqualTo("THE_CURRENT_HASH_OF_BLOCK_5");
        }

        @Test
        @DisplayName("validator signature and validatorId are set on new block")
        void validatorSignatureIsSet() {
            UUID validatorId = UUID.randomUUID();
            String signature = "BASE64_SIGNATURE";

            Block latest = buildBlock(0L, "genesis", "GENESIS");
            latest.setCurrentHash("genesisHash");

            when(blockRepository.findLatestBlock()).thenReturn(Optional.of(latest));
            when(cryptoService.sha256(any())).thenReturn("blockHash");
            when(consensusService.signBlock("blockHash"))
                .thenReturn(new ConsensusService.ApprovalResult(validatorId, signature));
            when(blockRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            Block result = blockchainService.appendBlock("vote");

            assertThat(result.getValidatorId()).isEqualTo(validatorId);
            assertThat(result.getValidatorSignature()).isEqualTo(signature);
        }

        @Test
        @DisplayName("throws IllegalStateException when chain is not initialised")
        void throwsWhenChainNotInitialised() {
            when(blockRepository.findLatestBlock()).thenReturn(Optional.empty());

            assertThatThrownBy(() -> blockchainService.appendBlock("vote"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("genesis block missing");
        }
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private Block buildBlock(Long index, String prevHash, String voteData) {
        return Block.builder()
                .blockId(UUID.randomUUID())
                .blockIndex(index)
                .previousHash(prevHash)
                .voteData(voteData)
                .createdAt(LocalDateTime.now())
                .build();
    }
}