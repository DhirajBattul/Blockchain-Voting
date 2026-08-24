package com.dhiraj.blockchain_voting.service;

import com.dhiraj.blockchain_voting.dto.request.CastVoteRequest;
import com.dhiraj.blockchain_voting.entity.*;
import com.dhiraj.blockchain_voting.enums.ElectionStatus;
import com.dhiraj.blockchain_voting.exception.*;
import com.dhiraj.blockchain_voting.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Unit tests for VotingService.
 * Uses Mockito — no DB, no Spring context.
 * Tests the vote-casting business rules and the two regression fixes
 * around saveAndFlush() / narrowed exception handling.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("VotingService")
class VotingServiceTest {

    @Mock private VoterRepository            voterRepository;
    @Mock private ElectionRepository         electionRepository;
    @Mock private CandidateRepository        candidateRepository;
    @Mock private VoteRepository             voteRepository;
    @Mock private VoterEligibilityRepository eligibilityRepository;
    @Mock private BlockchainService          blockchainService;
    @Mock private CryptoService              cryptoService;
    @Mock private ObjectMapper               objectMapper;

    private VotingService votingService;

    // SecurityContextHolder.getContext() is a static call — Mockito can't
    // intercept static methods with a plain @Mock, so we open a
    // MockedStatic in setUp() and close it in tearDown() for every test.
    private MockedStatic<SecurityContextHolder> securityContextHolderMock;

    private Voter voter;
    private Election activeElection;
    private Candidate candidate;
    private CastVoteRequest request;

    @BeforeEach
    void setUp() {
        votingService = new VotingService(
                voterRepository, electionRepository, candidateRepository,
                voteRepository, eligibilityRepository, blockchainService,
                cryptoService, objectMapper
        );

        UUID voterId = UUID.randomUUID();
        UUID electionId = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();

        voter = Voter.builder()
                .voterId(voterId)
                .email("voter@example.com")
                .publicKey("fake-base64-public-key")
                .build();

        activeElection = Election.builder()
                .electionId(electionId)
                .title("Test Election")
                .status(ElectionStatus.ACTIVE)
                .startTime(LocalDateTime.now().minusHours(1))
                .endTime(LocalDateTime.now().plusHours(1))
                .totalVotes(0)
                .build();

        candidate = Candidate.builder()
                .candidateId(candidateId)
                .name("Test Candidate")
                .election(activeElection)
                .voteCount(0)
                .build();

        request = new CastVoteRequest();
        request.setElectionId(electionId);
        request.setCandidateId(candidateId);
        request.setDigitalSignature("fake-signature");

        // Authenticated as `voter` for every test in this class
        securityContextHolderMock = mockStatic(SecurityContextHolder.class);
        SecurityContext securityContext = mock(SecurityContext.class);
        Authentication authentication = mock(Authentication.class);
        securityContextHolderMock.when(SecurityContextHolder::getContext).thenReturn(securityContext);
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getName()).thenReturn(voter.getEmail());
    }

    @AfterEach
    void tearDown() {
        securityContextHolderMock.close();
    }

    // ── Happy path ──────────────────────────────────────────────────────────

    @Nested
    @DisplayName("castVote — happy path")
    class HappyPathTests {

        @Test
        @DisplayName("valid signature on active election succeeds and seals a block")
        void castVoteSucceeds() {
            when(voterRepository.findByEmail(voter.getEmail())).thenReturn(Optional.of(voter));
            when(electionRepository.findById(activeElection.getElectionId()))
                    .thenReturn(Optional.of(activeElection));
            when(candidateRepository.findById(candidate.getCandidateId()))
                    .thenReturn(Optional.of(candidate));
            when(eligibilityRepository.findByVoterAndElectionForUpdate(any(), any()))
                    .thenReturn(Optional.empty()); // first-time voter, no row yet
            when(cryptoService.decodePublicKey(voter.getPublicKey())).thenReturn(null);
            when(cryptoService.verify(any(), any(), any())).thenReturn(true);

            Vote savedVote = Vote.builder()
                    .voteId(UUID.randomUUID())
                    .voter(voter)
                    .election(activeElection)
                    .candidate(candidate)
                    .createdAt(LocalDateTime.now())
                    .build();
            when(voteRepository.saveAndFlush(any())).thenReturn(savedVote);
            when(voteRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            Block block = Block.builder()
                    .blockId(UUID.randomUUID())
                    .blockIndex(5L)
                    .currentHash("deadbeef")
                    .build();
            when(blockchainService.appendBlock(any())).thenReturn(block);

            var response = votingService.castVote(request);

            assertThat(response).isNotNull();
            assertThat(response.getBlockIndex()).isEqualTo(5L);
            assertThat(response.getElectionId()).isEqualTo(activeElection.getElectionId());
            assertThat(response.getCandidateId()).isEqualTo(candidate.getCandidateId());

            // Confirms the insert actually happened synchronously (the flush fix)
            verify(voteRepository).saveAndFlush(any());
            // Confirms downstream side-effects ran
            verify(candidateRepository).save(candidate);
            verify(electionRepository).save(activeElection);
            assertThat(candidate.getVoteCount()).isEqualTo(1);
            assertThat(activeElection.getTotalVotes()).isEqualTo(1);
        }
    }

    // ── Validation failures ─────────────────────────────────────────────────

    @Nested
    @DisplayName("castVote — validation failures")
    class ValidationFailureTests {

        @Test
        @DisplayName("invalid signature is rejected and never reaches the database")
        void invalidSignatureRejected() {
            when(voterRepository.findByEmail(voter.getEmail())).thenReturn(Optional.of(voter));
            when(electionRepository.findById(activeElection.getElectionId()))
                    .thenReturn(Optional.of(activeElection));
            when(candidateRepository.findById(candidate.getCandidateId()))
                    .thenReturn(Optional.of(candidate));
            when(eligibilityRepository.findByVoterAndElectionForUpdate(any(), any()))
                    .thenReturn(Optional.empty());
            when(cryptoService.decodePublicKey(any())).thenReturn(null);
            when(cryptoService.verify(any(), any(), any())).thenReturn(false);

            assertThatThrownBy(() -> votingService.castVote(request))
                    .isInstanceOf(InvalidSignatureException.class);

            // The most important assertion here: nothing was persisted.
            verify(voteRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("election in DRAFT status is rejected")
        void draftElectionRejected() {
            activeElection.setStatus(ElectionStatus.DRAFT);

            when(voterRepository.findByEmail(voter.getEmail())).thenReturn(Optional.of(voter));
            when(electionRepository.findById(activeElection.getElectionId()))
                    .thenReturn(Optional.of(activeElection));

            assertThatThrownBy(() -> votingService.castVote(request))
                    .isInstanceOf(ElectionNotActiveException.class);
        }

        @Test
        @DisplayName("election in CLOSED status is rejected")
        void closedElectionRejected() {
            activeElection.setStatus(ElectionStatus.CLOSED);

            when(voterRepository.findByEmail(voter.getEmail())).thenReturn(Optional.of(voter));
            when(electionRepository.findById(activeElection.getElectionId()))
                    .thenReturn(Optional.of(activeElection));

            assertThatThrownBy(() -> votingService.castVote(request))
                    .isInstanceOf(ElectionNotActiveException.class);
        }

        @Test
        @DisplayName("status is ACTIVE but current time is before startTime")
        void beforeStartTimeRejected() {
            activeElection.setStartTime(LocalDateTime.now().plusHours(1));
            activeElection.setEndTime(LocalDateTime.now().plusHours(2));

            when(voterRepository.findByEmail(voter.getEmail())).thenReturn(Optional.of(voter));
            when(electionRepository.findById(activeElection.getElectionId()))
                    .thenReturn(Optional.of(activeElection));

            assertThatThrownBy(() -> votingService.castVote(request))
                    .isInstanceOf(ElectionNotActiveException.class);
        }

        @Test
        @DisplayName("status is ACTIVE but current time is after endTime")
        void afterEndTimeRejected() {
            activeElection.setStartTime(LocalDateTime.now().minusHours(2));
            activeElection.setEndTime(LocalDateTime.now().minusHours(1));

            when(voterRepository.findByEmail(voter.getEmail())).thenReturn(Optional.of(voter));
            when(electionRepository.findById(activeElection.getElectionId()))
                    .thenReturn(Optional.of(activeElection));

            assertThatThrownBy(() -> votingService.castVote(request))
                    .isInstanceOf(ElectionNotActiveException.class);
        }

        @Test
        @DisplayName("candidate belonging to a different election is rejected")
        void candidateFromDifferentElectionRejected() {
            Election otherElection = Election.builder().electionId(UUID.randomUUID()).build();
            candidate.setElection(otherElection);

            when(voterRepository.findByEmail(voter.getEmail())).thenReturn(Optional.of(voter));
            when(electionRepository.findById(activeElection.getElectionId()))
                    .thenReturn(Optional.of(activeElection));
            when(candidateRepository.findById(candidate.getCandidateId()))
                    .thenReturn(Optional.of(candidate));

            assertThatThrownBy(() -> votingService.castVote(request))
                    .isInstanceOf(CandidateNotFoundException.class);
        }

        @Test
        @DisplayName("eligibility row already marked hasVoted=true is rejected")
        void alreadyVotedViaEligibilityRowRejected() {
            VoterEligibility eligibility = VoterEligibility.builder()
                    .voter(voter)
                    .election(activeElection)
                    .hasVoted(true)
                    .build();

            when(voterRepository.findByEmail(voter.getEmail())).thenReturn(Optional.of(voter));
            when(electionRepository.findById(activeElection.getElectionId()))
                    .thenReturn(Optional.of(activeElection));
            when(candidateRepository.findById(candidate.getCandidateId()))
                    .thenReturn(Optional.of(candidate));
            when(eligibilityRepository.findByVoterAndElectionForUpdate(any(), any()))
                    .thenReturn(Optional.of(eligibility));

            assertThatThrownBy(() -> votingService.castVote(request))
                    .isInstanceOf(DuplicateVoteException.class);

            verify(voteRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("unauthenticated / unknown voter email throws AuthenticatedVoterNotFoundException")
        void unknownVoterEmailRejected() {
            when(voterRepository.findByEmail(voter.getEmail())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> votingService.castVote(request))
                    .isInstanceOf(AuthenticatedVoterNotFoundException.class);
        }
    }

    // ── Regression tests: saveAndFlush + narrowed exception handling ──────────

    @Nested
    @DisplayName("castVote — duplicate vote race condition (regression)")
    class DuplicateVoteRegressionTests {

        @Test
        @DisplayName("uq_vote_voter_election violation becomes a clean DuplicateVoteException")
        void duplicateVoteConstraintBecomesDuplicateVoteException() {
            when(voterRepository.findByEmail(voter.getEmail())).thenReturn(Optional.of(voter));
            when(electionRepository.findById(activeElection.getElectionId()))
                    .thenReturn(Optional.of(activeElection));
            when(candidateRepository.findById(candidate.getCandidateId()))
                    .thenReturn(Optional.of(candidate));
            when(eligibilityRepository.findByVoterAndElectionForUpdate(any(), any()))
                    .thenReturn(Optional.empty());
            when(cryptoService.decodePublicKey(any())).thenReturn(null);
            when(cryptoService.verify(any(), any(), any())).thenReturn(true);

            // Simulates two concurrent requests both passing the checks above,
            // then Postgres rejecting the second INSERT at the DB level.
            DataIntegrityViolationException dbError = new DataIntegrityViolationException(
                    "ERROR: duplicate key value violates unique constraint \"uq_vote_voter_election\"");
            when(voteRepository.saveAndFlush(any())).thenThrow(dbError);

            assertThatThrownBy(() -> votingService.castVote(request))
                    .isInstanceOf(DuplicateVoteException.class);
        }

        @Test
        @DisplayName("unrelated constraint violation is NOT misreported as a duplicate vote")
        void unrelatedConstraintViolationPropagatesUnchanged() {
            when(voterRepository.findByEmail(voter.getEmail())).thenReturn(Optional.of(voter));
            when(electionRepository.findById(activeElection.getElectionId()))
                    .thenReturn(Optional.of(activeElection));
            when(candidateRepository.findById(candidate.getCandidateId()))
                    .thenReturn(Optional.of(candidate));
            when(eligibilityRepository.findByVoterAndElectionForUpdate(any(), any()))
                    .thenReturn(Optional.empty());
            when(cryptoService.decodePublicKey(any())).thenReturn(null);
            when(cryptoService.verify(any(), any(), any())).thenReturn(true);

            // A DIFFERENT constraint entirely — nothing to do with duplicate votes.
            DataIntegrityViolationException dbError = new DataIntegrityViolationException(
                    "ERROR: null value in column \"digital_signature\" violates not-null constraint");
            when(voteRepository.saveAndFlush(any())).thenThrow(dbError);

            // Must propagate as-is — converting this to DuplicateVoteException
            // would tell the voter "you already voted" when that isn't true.
            assertThatThrownBy(() -> votingService.castVote(request))
                    .isInstanceOf(DataIntegrityViolationException.class)
                    .isNotInstanceOf(DuplicateVoteException.class);
        }
    }
}