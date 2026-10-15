package com.airexon.trainertrack.session;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.LockModeType;

public interface TrainingSessionRepository
        extends JpaRepository<TrainingSession, Long>, JpaSpecificationExecutor<TrainingSession> {

    @EntityGraph(attributePaths = {"trainer", "branch"})
    Optional<TrainingSession> findFirstByTrainerIdAndStatus(Long trainerId, SessionStatus status);

    @EntityGraph(attributePaths = {"trainer", "branch"})
    Optional<TrainingSession> findWithDetailsById(Long id);

    /** Locking (current, not snapshot) read of a session, taken after the trainer lock. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from TrainingSession s join fetch s.trainer join fetch s.branch where s.id = :id")
    Optional<TrainingSession> findWithDetailsByIdForUpdate(Long id);

    @EntityGraph(attributePaths = {"trainer", "branch"})
    List<TrainingSession> findByStatusOrderByStartedAtDesc(SessionStatus status);

    @EntityGraph(attributePaths = {"trainer", "branch"})
    List<TrainingSession> findByTrainerIdOrderByStartedAtDesc(Long trainerId, Pageable pageable);

    @EntityGraph(attributePaths = {"trainer", "branch"})
    List<TrainingSession> findByStartedAtGreaterThanEqualAndStartedAtLessThanOrderByStartedAtAsc(Instant from,
            Instant to);

    @EntityGraph(attributePaths = {"trainer", "branch"})
    List<TrainingSession> findTop10ByOrderByStartedAtDesc();

    @Query("select s.trainer.id from TrainingSession s where s.id = :id")
    Optional<Long> findTrainerIdById(Long id);

    @Query("select s.id from TrainingSession s where s.status = com.airexon.trainertrack.session.SessionStatus.ACTIVE "
            + "and s.startedAt < :cutoff")
    List<Long> findActiveIdsStartedBefore(Instant cutoff);

    @Transactional
    @Modifying
    @Query("update TrainingSession s set s.startLatitude = 0, s.startLongitude = 0, s.endLatitude = null, "
            + "s.endLongitude = null, s.locationErased = true where s.startedAt < :cutoff and s.locationErased = false "
            + "and s.status = com.airexon.trainertrack.session.SessionStatus.COMPLETED")
    int eraseLocationsBefore(Instant cutoff);

    @Query("select coalesce(sum(s.durationSeconds), 0) from TrainingSession s "
            + "where s.status = com.airexon.trainertrack.session.SessionStatus.COMPLETED and s.endedAt >= :from")
    long sumCompletedSecondsEndedSince(Instant from);

    long countByStatus(SessionStatus status);

    long countByStartedAtGreaterThanEqualAndStartedAtLessThan(Instant from, Instant to);

    long countByTrainerIdAndStartedAtGreaterThanEqual(Long trainerId, Instant from);

    long countByStatusAndEndedAtGreaterThanEqual(SessionStatus status, Instant from);

    @Query("select count(s) from TrainingSession s where s.startedAt >= :from and "
            + "((s.flagged = true and s.reviewStatus = com.airexon.trainertrack.session.ReviewStatus.PENDING) "
            + "or s.reviewStatus = com.airexon.trainertrack.session.ReviewStatus.FLAGGED)")
    long countFlaggedSince(Instant from);

    @Query("select coalesce(sum(s.durationSeconds), 0) from TrainingSession s "
            + "where s.trainer.id = :trainerId and s.status = com.airexon.trainertrack.session.SessionStatus.COMPLETED "
            + "and s.startedAt >= :from")
    long sumCompletedSecondsForTrainerSince(Long trainerId, Instant from);
}
