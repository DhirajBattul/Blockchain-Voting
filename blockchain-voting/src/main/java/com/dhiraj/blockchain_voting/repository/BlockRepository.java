package com.dhiraj.blockchain_voting.repository;

import com.dhiraj.blockchain_voting.entity.Block;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BlockRepository extends JpaRepository<Block, UUID> {

    // Fetch the highest index block (tip of the chain)
    @Query("SELECT b FROM Block b ORDER BY b.blockIndex DESC LIMIT 1")
    Optional<Block> findLatestBlock();

    // Full ordered chain — needed for audit/verify traversal
    List<Block> findAllByOrderByBlockIndexAsc();
}