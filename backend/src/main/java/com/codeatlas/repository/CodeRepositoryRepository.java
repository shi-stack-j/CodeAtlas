package com.codeatlas.repository;

import com.codeatlas.entity.CodeRepository;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CodeRepositoryRepository extends JpaRepository<CodeRepository, UUID> {

    List<CodeRepository> findAllByUserIdOrderByCreatedAtDesc(UUID userId);

    Optional<CodeRepository> findByIdAndUserId(UUID id, UUID userId);

    boolean existsByUserIdAndFullNameIgnoreCase(UUID userId, String fullName);
}
