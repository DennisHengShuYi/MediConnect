package com.mediconnect.spring.user;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.mediconnect.api.dto.AccountStatus;
import com.mediconnect.api.dto.Role;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface UserAccountRepository extends JpaRepository<UserAccount, Long> {

    boolean existsByRole(Role role);

    Optional<UserAccount> findByEmail(String email);

    List<UserAccount> findByIdInOrderById(Collection<Long> ids);

    List<UserAccount> findByRoleAndStatusOrderById(Role role, AccountStatus status);

    /**
     * Use this before changing an account. It makes other changes to the same account wait, so two admins
     * cannot both approve a doctor.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from UserAccount u where u.id = :id")
    Optional<UserAccount> findForChange(Long id);

    /** The pattern is in lower case, and "!" comes before a "%" or "_" that is meant literally. */
    @Query("""
            select u from UserAccount u
            where lower(u.name) like :pattern escape '!' or u.email like :pattern escape '!'
            order by u.name, u.id""")
    List<UserAccount> search(String pattern);

    @Query("""
            select u from UserAccount u
            where u.role = :role
              and (lower(u.name) like :pattern escape '!' or u.email like :pattern escape '!')
            order by u.name, u.id""")
    List<UserAccount> searchByRole(Role role, String pattern);
}
