package com.codeatlas.repository;

import com.codeatlas.entity.AiProviderConfiguration;
import com.codeatlas.entity.AiProviderId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AiProviderConfigurationRepository extends JpaRepository<AiProviderConfiguration, UUID> {

    List<AiProviderConfiguration> findAllByUserIdOrderByCreatedAtDesc(UUID userId);

    Optional<AiProviderConfiguration> findByIdAndUserId(UUID id, UUID userId);

    Optional<AiProviderConfiguration> findByUserIdAndProviderId(UUID userId, AiProviderId providerId);

    boolean existsByUserIdAndProviderId(UUID userId, AiProviderId providerId);
}
