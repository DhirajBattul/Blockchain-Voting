package com.dhiraj.blockchain_voting.repository;

import com.dhiraj.blockchain_voting.entity.AuditCheckpoint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AuditCheckpointRepository extends JpaRepository<AuditCheckpoint, Long> {
    // Singleton row — always use findById(1L) or save(checkpoint)
}