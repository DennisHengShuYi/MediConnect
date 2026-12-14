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

/** The table auth_token: one row for each device a person is signed in on. */
@Entity
@Table(indexes = @Index(name = "auth_token_user", columnList = "userId"))
@Getter
@NoArgsConstructor
class AuthToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** See {@link Tokens}. The real token is never saved. */
    @Column(nullable = false, unique = true, length = Tokens.HASH_LENGTH)
    private String tokenHash;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    AuthToken(String tokenHash, Long userId, LocalDateTime createdAt) {
        this.tokenHash = tokenHash;
        this.userId = userId;
        this.createdAt = createdAt;
    }
}
