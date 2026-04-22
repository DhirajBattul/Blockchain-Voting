package com.dhiraj.blockchain_voting.repository;

import com.dhiraj.blockchain_voting.entity.Validator;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface ValidatorRepository extends JpaRepository<Validator, UUID> {
    List<Validator> findByIsActiveTrue();
}