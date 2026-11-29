package com.dgi.recouvrement.repository;

import com.dgi.recouvrement.entity.TypeOperation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TypeOperationRepository extends JpaRepository<TypeOperation, Integer> {
    Optional<TypeOperation> findByCode(String code);
}
