package com.tracker.AIService.silpo.repository;

import com.tracker.AIService.silpo.models.SilpoConnection;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface SilpoConnectionRepository extends JpaRepository<SilpoConnection, Long> {

    Optional<SilpoConnection> findByUserId(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from SilpoConnection c where c.userId = :userId")
    Optional<SilpoConnection> findByUserIdForUpdate(@Param("userId") Long userId);

    void deleteByUserId(Long userId);
}