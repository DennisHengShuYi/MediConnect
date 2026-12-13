package com.mediconnect.spring.user;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface AuthTokenRepository extends JpaRepository<AuthToken, Long> {

    /** The person who signed in with this token, if their account is still active. */
    @Query("""
            select u from UserAccount u, AuthToken t
            where t.tokenHash = :tokenHash and u.id = t.userId
              and u.status = com.mediconnect.api.dto.AccountStatus.ACTIVE""")
    Optional<UserAccount> findActiveUser(String tokenHash);

    @Modifying
    @Query("delete from AuthToken t where t.tokenHash = :tokenHash")
    void deleteToken(String tokenHash);

    /** Signs the person out on every device. */
    @Modifying
    @Query("delete from AuthToken t where t.userId = :userId")
    void deleteAllOf(Long userId);
}
