package com.codeatlas.repository;

import com.codeatlas.entity.UserRecoveryCode;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface UserRecoveryCodeRepository extends JpaRepository<UserRecoveryCode, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT rc FROM UserRecoveryCode rc WHERE rc.user.id = :userId AND rc.codeHash = :codeHash AND rc.used = false")
    Optional<UserRecoveryCode> findUnusedByUserIdAndCodeHashForUpdate(
            @Param("userId") UUID userId,
            @Param("codeHash") String codeHash
    );

    long countByUserIdAndUsedFalse(UUID userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM UserRecoveryCode rc WHERE rc.user.id = :userId")
    int deleteAllByUserId(@Param("userId") UUID userId);
}
