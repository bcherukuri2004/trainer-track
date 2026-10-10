package com.airexon.trainertrack.user;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByRole(Role role);

    List<User> findByRoleOrderByFullNameAsc(Role role);

    long countByRole(Role role);

    long countByRoleAndActiveTrue(Role role);

    /** Targeted update so recording a login can never overwrite a concurrent admin change to the user. */
    @Modifying
    @Query("update User u set u.lastLoginAt = :at where u.id = :id")
    int touchLastLogin(Long id, java.time.Instant at);

    /** Locks every admin row, so "never leave zero active admins" can't be raced. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.role = :role order by u.id")
    List<User> findByRoleForUpdate(Role role);

    /** Row lock used to serialise session start/end for one trainer. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(Long id);
}
