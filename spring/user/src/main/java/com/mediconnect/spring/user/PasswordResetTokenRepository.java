package com.mediconnect.spring.user;

import java.time.LocalDateTime;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    @Query("select t.userId from PasswordResetToken t where t.tokenHash = :tokenHash")
    Optional<Long> findUserId(String tokenHash);

    /** Reads the newest state, even if another request has just used the link. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from PasswordResetToken t where t.tokenHash = :tokenHash")
    Optional<PasswordResetToken> findForChange(String tokenHash);

    /** After a reset, no older link of the same person works either. */
    @Modifying
    @Query("update PasswordResetToken t set t.usedAt = :now where t.userId = :userId and t.usedAt is null")
    void useAllOf(Long userId, LocalDateTime now);

    @Transactional
    @Modifying
    @Query("update PasswordResetToken t set t.sentAt = :now where t.id = :id")
    void saveSendingTime(Long id, LocalDateTime now);
}
