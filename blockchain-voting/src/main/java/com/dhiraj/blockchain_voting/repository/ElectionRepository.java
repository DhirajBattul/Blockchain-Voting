package com.dhiraj.blockchain_voting.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dhiraj.blockchain_voting.entity.Election;
import com.dhiraj.blockchain_voting.enums.ElectionStatus;

public interface ElectionRepository extends JpaRepository<Election, UUID> {
    List<Election> findByStatus(ElectionStatus status);
}
 