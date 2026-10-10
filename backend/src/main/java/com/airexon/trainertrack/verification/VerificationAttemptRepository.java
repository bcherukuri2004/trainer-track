package com.airexon.trainertrack.verification;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface VerificationAttemptRepository
        extends JpaRepository<VerificationAttempt, Long>, JpaSpecificationExecutor<VerificationAttempt> {

    @Override
    @EntityGraph(attributePaths = {"trainer", "branch", "session"})
    Page<VerificationAttempt> findAll(Specification<VerificationAttempt> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"trainer", "branch", "session"})
    List<VerificationAttempt> findByCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtAsc(Instant from,
            Instant to);

    @EntityGraph(attributePaths = {"trainer", "branch", "session"})
    List<VerificationAttempt> findTop10ByOrderByCreatedAtDesc();

    long countBySuccessFalseAndCreatedAtGreaterThanEqual(Instant from);

    @Transactional
    @Modifying
    @Query("update VerificationAttempt v set v.latitude = null, v.longitude = null where v.createdAt < :cutoff "
            + "and v.latitude is not null")
    int eraseLocationsBefore(Instant cutoff);

    long countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant from, Instant to);

    long countBySuccessTrueAndCreatedAtGreaterThanEqual(Instant from);
}
