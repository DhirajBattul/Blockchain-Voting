package com.dhiraj.blockchain_voting.repository;

import com.dhiraj.blockchain_voting.entity.Vote;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface VoteRepository extends JpaRepository<Vote, UUID> {
    List<Vote> findByElectionElectionId(UUID electionId);
    boolean existsByVoterVoterIdAndElectionElectionId(UUID voterId, UUID electionId);
}