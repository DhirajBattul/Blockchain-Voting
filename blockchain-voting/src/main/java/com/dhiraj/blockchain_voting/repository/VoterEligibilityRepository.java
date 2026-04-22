package com.dhiraj.blockchain_voting.repository;

import com.dhiraj.blockchain_voting.entity.VoterEligibility;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
import java.util.UUID;

public interface VoterEligibilityRepository extends JpaRepository<VoterEligibility, UUID> {

    // Pessimistic write lock — prevents two concurrent votes from the same voter
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT ve FROM VoterEligibility ve WHERE ve.voter.voterId = :voterId AND ve.election.electionId = :electionId")
    Optional<VoterEligibility> findByVoterAndElectionForUpdate(
            @Param("voterId") UUID voterId,
            @Param("electionId") UUID electionId);

            

    Optional<VoterEligibility> findByVoterVoterIdAndElectionElectionId(UUID voterId, UUID electionId);
}