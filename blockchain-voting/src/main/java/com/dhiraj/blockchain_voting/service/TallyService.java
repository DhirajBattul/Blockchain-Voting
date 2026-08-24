package com.dhiraj.blockchain_voting.service;

import com.dhiraj.blockchain_voting.dto.response.TallyResponse;
import com.dhiraj.blockchain_voting.entity.Block;
import com.dhiraj.blockchain_voting.entity.Candidate;
import com.dhiraj.blockchain_voting.entity.Election;
import com.dhiraj.blockchain_voting.enums.ElectionStatus;
import com.dhiraj.blockchain_voting.exception.ElectionNotFoundException;
import com.dhiraj.blockchain_voting.repository.BlockRepository;
import com.dhiraj.blockchain_voting.repository.CandidateRepository;
import com.dhiraj.blockchain_voting.repository.ElectionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * TallyService computes election results by traversing the blockchain.
 *
 * Results are only available once an election is CLOSED.
 * Allowing results during an ACTIVE election would influence
 * voters who haven't cast their vote yet (bandwagon effect).
 *
 * Vote counts are derived entirely from the blockchain — not from
 * the candidate.voteCount DB column. The DB column is shown alongside
 * for comparison. Any mismatch flags a potential tamper warning.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TallyService {

    private final ElectionRepository  electionRepository;
    private final CandidateRepository candidateRepository;
    private final BlockRepository     blockRepository;
    private final BlockchainService   blockchainService;
    private final ConsensusService    consensusService;
    private final ObjectMapper        objectMapper;

    @Transactional(readOnly = true)
    public TallyResponse computeTally(UUID electionId) {
        Election election = electionRepository.findById(electionId)
                .orElseThrow(() -> new ElectionNotFoundException(
                        "Election not found: " + electionId));

        // Results only available once voting is closed
        if (election.getStatus() != ElectionStatus.CLOSED
                && election.getStatus() != ElectionStatus.TALLIED) {
            throw new IllegalStateException(
                    "Results for election '" + election.getTitle() + "' are not available yet. "
                    + "The election must be CLOSED before results can be viewed. "
                    + "Current status: " + election.getStatus());
        }

        List<Candidate> candidates = candidateRepository
                .findByElectionElectionId(electionId);

        // Step 1: validate the full chain before counting
        boolean chainValid = validateChain();

        // Step 2: traverse chain and count votes for this election
        Map<UUID, Integer> blockchainCounts = countVotesFromChain(electionId);

        // Step 3: build ranked results
        int totalOnChain = blockchainCounts.values().stream()
                .mapToInt(Integer::intValue).sum();

        List<TallyResponse.CandidateResult> results = buildRankedResults(
                candidates, blockchainCounts, totalOnChain);

        // Step 4: determine winner or tie
        // Only ever declare a winner when the chain passed integrity validation.
        // Returning a winner alongside chainValid=false would let a UI (or an
        // integrator that only checks `winner`) present an unverified result
        // as if it were certified — that's exactly the failure mode the
        // chainValid flag exists to prevent.
        boolean isTie = false;
        TallyResponse.CandidateResult winner = null;

        if (chainValid && !results.isEmpty() && totalOnChain > 0) {
            int topVotes = results.get(0).getBlockchainVoteCount();
            long topCount = results.stream()
                    .filter(r -> r.getBlockchainVoteCount() == topVotes)
                    .count();
            isTie = topCount > 1;
            winner = isTie ? null : results.get(0);
        }

        // Step 5: compare blockchain counts vs DB counts
        boolean countsMatch = results.stream()
                .allMatch(TallyResponse.CandidateResult::isCountVerified);

        if (!countsMatch) {
            log.warn("TALLY MISMATCH for election '{}': blockchain counts differ from DB counts. "
                    + "Possible DB tampering.", election.getTitle());
        }

        String message = buildMessage(chainValid, countsMatch, winner, isTie,
                totalOnChain, election.getTitle());

        return TallyResponse.builder()
                .electionId(election.getElectionId())
                .electionTitle(election.getTitle())
                .electionStatus(election.getStatus())
                .totalVotesOnChain(totalOnChain)
                .totalVotesInDb(election.getTotalVotes())
                .chainValid(chainValid)
                .countsMatch(countsMatch)
                .winner(winner)
                .isTie(isTie)
                .results(results)
                .tallyComputedAt(LocalDateTime.now())
                .message(message)
                .build();
    }

    // ── Chain traversal ───────────────────────────────────────────────────────

    private Map<UUID, Integer> countVotesFromChain(UUID electionId) {
        List<Block> chain = blockRepository.findAllByOrderByBlockIndexAsc();
        Map<UUID, Integer> counts = new HashMap<>();

        for (Block block : chain) {
            if ("GENESIS".equals(block.getVoteData())) {
                continue;
            }
            try {
                JsonNode node = objectMapper.readTree(block.getVoteData());

                String blockElectionId = node.path("electionId").asText();
                if (!electionId.toString().equals(blockElectionId)) {
                    continue;
                }

                String candidateIdStr = node.path("candidateId").asText();
                if (candidateIdStr.isBlank()) {
                    log.warn("Block #{} has empty candidateId — skipping",
                            block.getBlockIndex());
                    continue;
                }

                counts.merge(UUID.fromString(candidateIdStr), 1, Integer::sum);

            } catch (Exception e) {
                log.error("Failed to parse voteData in block #{}: {}",
                        block.getBlockIndex(), e.getMessage());
            }
        }

        log.info("Chain traversal complete for election {}: {} votes found",
                electionId,
                counts.values().stream().mapToInt(i -> i).sum());

        return counts;
    }

    private List<TallyResponse.CandidateResult> buildRankedResults(
            List<Candidate> candidates,
            Map<UUID, Integer> blockchainCounts,
            int totalOnChain) {

        List<TallyResponse.CandidateResult> results = candidates.stream()
                .map(candidate -> {
                    int chainCount = blockchainCounts
                            .getOrDefault(candidate.getCandidateId(), 0);
                    int dbCount    = candidate.getVoteCount();
                    double percentage = totalOnChain == 0 ? 0.0
                            : Math.round((chainCount * 100.0 / totalOnChain) * 100.0) / 100.0;

                    return TallyResponse.CandidateResult.builder()
                            .candidateId(candidate.getCandidateId())
                            .name(candidate.getName())
                            .party(candidate.getParty())
                            .description(candidate.getDescription())
                            .blockchainVoteCount(chainCount)
                            .dbVoteCount(dbCount)
                            .countVerified(chainCount == dbCount)
                            .votePercentage(percentage)
                            .build();
                })
                .sorted(Comparator.comparingInt(
                        TallyResponse.CandidateResult::getBlockchainVoteCount).reversed())
                .collect(Collectors.toList());

        for (int i = 0; i < results.size(); i++) {
            results.get(i).setRank(i + 1);
        }
        return results;
    }

    private boolean validateChain() {
        List<Block> chain = blockRepository.findAllByOrderByBlockIndexAsc();
        if (chain.isEmpty()) return false;

        for (int i = 0; i < chain.size(); i++) {
            Block block = chain.get(i);

            if (!blockchainService.computeHash(block).equals(block.getCurrentHash())) {
                log.error("HASH MISMATCH at block #{} during tally", block.getBlockIndex());
                return false;
            }
            if (!consensusService.verifyBlockSignature(block)) {
                log.error("INVALID SIGNATURE at block #{} during tally", block.getBlockIndex());
                return false;
            }
            if (i > 0 && !block.getPreviousHash()
                    .equals(chain.get(i - 1).getCurrentHash())) {
                log.error("CHAIN LINK BROKEN at block #{} during tally", block.getBlockIndex());
                return false;
            }
        }
        return true;
    }

    private String buildMessage(boolean chainValid, boolean countsMatch,
                                TallyResponse.CandidateResult winner, boolean isTie,
                                int totalVotes, String electionTitle) {
        if (!chainValid) {
            return "WARNING: Chain integrity check FAILED. "
                    + "Results are UNVERIFIED — the blockchain may have been tampered with.";
        }
        if (!countsMatch) {
            return "WARNING: Blockchain counts differ from database counts. "
                    + "Possible database tampering detected. Blockchain counts are authoritative.";
        }
        if (totalVotes == 0) {
            return "No votes were cast in '" + electionTitle + "'.";
        }
        if (isTie) {
            return "Election '" + electionTitle
                    + "' result: TIE — multiple candidates share the top vote count.";
        }
        return "Election '" + electionTitle + "' result verified. "
                + "Winner: " + winner.getName()
                + " with " + winner.getBlockchainVoteCount()
                + " votes (" + winner.getVotePercentage() + "%). Chain is intact.";
    }
}