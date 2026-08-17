package com.dhiraj.blockchain_voting.service;

import com.dhiraj.blockchain_voting.dto.request.CreateElectionRequest;
import com.dhiraj.blockchain_voting.dto.response.ElectionResponse;
import com.dhiraj.blockchain_voting.dto.response.PagedResponse;
import com.dhiraj.blockchain_voting.entity.Candidate;
import com.dhiraj.blockchain_voting.entity.Election;
import com.dhiraj.blockchain_voting.entity.Voter;
import com.dhiraj.blockchain_voting.enums.ElectionStatus;
import com.dhiraj.blockchain_voting.exception.ElectionNotFoundException;
import com.dhiraj.blockchain_voting.repository.CandidateRepository;
import com.dhiraj.blockchain_voting.repository.ElectionRepository;
import com.dhiraj.blockchain_voting.repository.VoterRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ElectionService {

    private final ElectionRepository  electionRepository;
    private final CandidateRepository candidateRepository;
    private final VoterRepository     voterRepository;

    // ── Election CRUD ────────────────────────────────────────────────────────

    @Transactional
    public ElectionResponse createElection(CreateElectionRequest request) {
        if (request.getEndTime().isBefore(request.getStartTime())) {
            throw new IllegalArgumentException("End time must be after start time");
        }

        String adminEmail = SecurityContextHolder.getContext().getAuthentication().getName();
        UUID adminId = voterRepository.findByEmail(adminEmail)
                .map(Voter::getVoterId)
                .orElse(null);

        Election election = Election.builder()
                .title(request.getTitle())
                .description(request.getDescription())
                .startTime(request.getStartTime())
                .endTime(request.getEndTime())
                .status(ElectionStatus.DRAFT)
                .createdBy(adminId)
                .build();

        Election saved = electionRepository.save(election);

        List<Candidate> candidates = request.getCandidates().stream()
                .map(cr -> Candidate.builder()
                        .election(saved)
                        .name(cr.getName())
                        .party(cr.getParty())
                        .description(cr.getDescription())
                        .build())
                .toList();

        candidateRepository.saveAll(candidates);
        saved.getCandidates().addAll(candidates);

        log.info("Election created: '{}' ({})", saved.getTitle(), saved.getElectionId());
        return toResponse(saved);
    }

    @Transactional
    public ElectionResponse activateElection(UUID electionId) {
        Election election = findById(electionId);
        if (election.getStatus() != ElectionStatus.DRAFT) {
            throw new IllegalStateException("Only DRAFT elections can be activated");
        }
        election.setStatus(ElectionStatus.ACTIVE);
        return toResponse(electionRepository.save(election));
    }

    @Transactional
    public ElectionResponse closeElection(UUID electionId) {
        Election election = findById(electionId);
        if (election.getStatus() != ElectionStatus.ACTIVE) {
            throw new IllegalStateException("Only ACTIVE elections can be closed");
        }
        election.setStatus(ElectionStatus.CLOSED);
        return toResponse(electionRepository.save(election));
    }

    // ── Read queries ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public ElectionResponse getElection(UUID electionId) {
        return toResponse(findById(electionId));
    }

    /**
     * Paginated election list — used by GET /api/v1/elections?page=0&size=10
     * Sorted by createdAt descending so newest elections appear first.
     */
    @Transactional(readOnly = true)
    public PagedResponse<ElectionResponse> getAllElectionsPaged(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        Page<Election> result = electionRepository.findAll(pageable);

        List<ElectionResponse> content = result.getContent().stream()
                .map(this::toResponse)
                .toList();

        return PagedResponse.<ElectionResponse>builder()
                .content(content)
                .page(result.getNumber())
                .size(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .last(result.isLast())
                .first(result.isFirst())
                .build();
    }

    @Transactional(readOnly = true)
    public List<ElectionResponse> getActiveElections() {
        return electionRepository.findByStatus(ElectionStatus.ACTIVE)
                .stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<ElectionResponse> getElectionsForVoter(UUID voterId) {
        // Returns all elections — voter can see all when enrollment is not required
        return electionRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private Election findById(UUID id) {
        return electionRepository.findById(id)
                .orElseThrow(() -> new ElectionNotFoundException("Election not found: " + id));
    }

    /**
     * Maps Election entity to ElectionResponse.
     * Now includes createdAt, createdBy, and candidate description.
     */
    public ElectionResponse toResponse(Election election) {
        List<ElectionResponse.CandidateResponse> candidateResponses =
                candidateRepository.findByElectionElectionId(election.getElectionId())
                        .stream()
                        .map(c -> ElectionResponse.CandidateResponse.builder()
                                .candidateId(c.getCandidateId())
                                .name(c.getName())
                                .party(c.getParty())
                                .description(c.getDescription())   // now included
                                .voteCount(c.getVoteCount())
                                .build())
                        .toList();

        return ElectionResponse.builder()
                .electionId(election.getElectionId())
                .title(election.getTitle())
                .description(election.getDescription())
                .startTime(election.getStartTime())
                .endTime(election.getEndTime())
                .status(election.getStatus())
                .totalVotes(election.getTotalVotes())
                .createdBy(election.getCreatedBy())        // now included
                .createdAt(election.getCreatedAt())        // now included
                .candidates(candidateResponses)
                .build();
    }
}