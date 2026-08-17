package com.dhiraj.blockchain_voting.repository;

import com.dhiraj.blockchain_voting.entity.Vote;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VoteRepository extends JpaRepository<Vote, UUID> {
    List<Vote> findByElectionElectionId(UUID electionId);
    Optional<Vote> findByVoterVoterIdAndElectionElectionId(UUID voterId, UUID electionId);
    boolean existsByVoterVoterIdAndElectionElectionId(UUID voterId, UUID electionId);
}