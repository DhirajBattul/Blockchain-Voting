package com.dhiraj.blockchain_voting.repository;

import com.dhiraj.blockchain_voting.entity.Voter;
import com.dhiraj.blockchain_voting.enums.Role;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface VoterRepository extends JpaRepository<Voter, UUID> {
    Optional<Voter> findByEmail(String email);
    boolean existsByEmail(String email);
    boolean existsByRole(Role role);
}