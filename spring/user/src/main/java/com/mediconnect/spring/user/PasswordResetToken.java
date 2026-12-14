package com.mediconnect.spring.user;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;

/** The table password_reset_token: one row for each link that was sent. */
@Entity
@Table(indexes = @Index(name = "password_reset_token_user", columnList = "userId"))
@Getter
@NoArgsConstructor
class PasswordResetToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** See {@link Tokens}. The real token is only in the link. */
    @Column(nullable = false, unique = true, length = Tokens.HASH_LENGTH)
    private String tokenHash;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime expiresAt;

    /** Empty while the link can still be used. */
    private LocalDateTime usedAt;

    /** Empty when the email could not be sent. */
    private LocalDateTime sentAt;

    PasswordResetToken(String tokenHash, Long userId, LocalDateTime createdAt, LocalDateTime expiresAt) {
        this.tokenHash = tokenHash;
        this.userId = userId;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    boolean canBeUsedAt(LocalDateTime now) {
        return usedAt == null && now.isBefore(expiresAt);
    }
}
