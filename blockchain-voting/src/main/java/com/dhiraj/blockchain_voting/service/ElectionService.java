package com.dhiraj.blockchain_voting.service;

import com.dhiraj.blockchain_voting.dto.request.CreateElectionRequest;
import com.dhiraj.blockchain_voting.dto.response.ElectionResponse;
import com.dhiraj.blockchain_voting.entity.Candidate;
import com.dhiraj.blockchain_voting.entity.Election;
import com.dhiraj.blockchain_voting.enums.ElectionStatus;
import com.dhiraj.blockchain_voting.exception.ElectionNotFoundException;
import com.dhiraj.blockchain_voting.repository.CandidateRepository;
import com.dhiraj.blockchain_voting.repository.ElectionRepository;
import com.dhiraj.blockchain_voting.repository.VoterRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ElectionService {

    private final ElectionRepository electionRepository;
    private final CandidateRepository candidateRepository;
    private final VoterRepository     voterRepository;

    @Transactional
    public ElectionResponse createElection(CreateElectionRequest request) {
        if (request.getEndTime().isBefore(request.getStartTime())) {
            throw new IllegalArgumentException("End time must be after start time");
        }

        String adminEmail = SecurityContextHolder.getContext().getAuthentication().getName();
        UUID adminId = voterRepository.findByEmail(adminEmail)
                .map(v -> v.getVoterId())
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

        // Persist candidates linked to this election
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

    @Transactional(readOnly = true)
    public ElectionResponse getElection(UUID electionId) {
        return toResponse(findById(electionId));
    }

    @Transactional(readOnly = true)
    public List<ElectionResponse> getAllElections() {
        return electionRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ElectionResponse> getActiveElections() {
        return electionRepository.findByStatus(ElectionStatus.ACTIVE).stream()
                .map(this::toResponse)
                .toList();
    }

    private Election findById(UUID id) {
        return electionRepository.findById(id)
                .orElseThrow(() -> new ElectionNotFoundException("Election not found: " + id));
    }

    private ElectionResponse toResponse(Election election) {
        List<ElectionResponse.CandidateResponse> candidateResponses =
                candidateRepository.findByElectionElectionId(election.getElectionId())
                        .stream()
                        .map(c -> ElectionResponse.CandidateResponse.builder()
                                .candidateId(c.getCandidateId())
                                .name(c.getName())
                                .party(c.getParty())
                                .description(c.getDescription())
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
                .candidates(candidateResponses)
                .build();
    }
}