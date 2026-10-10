package com.airexon.trainertrack.session;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface TrainingSessionRepository
        extends JpaRepository<TrainingSession, Long>, JpaSpecificationExecutor<TrainingSession> {

    @EntityGraph(attributePaths = {"trainer", "branch"})
    Optional<TrainingSession> findFirstByTrainerIdAndStatus(Long trainerId, SessionStatus status);

    @EntityGraph(attributePaths = {"trainer", "branch"})
    Optional<TrainingSession> findWithDetailsById(Long id);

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

    long countByStatus(SessionStatus status);

    long countByStartedAtGreaterThanEqualAndStartedAtLessThan(Instant from, Instant to);

    long countByTrainerIdAndStartedAtGreaterThanEqual(Long trainerId, Instant from);

    long countByStatusAndEndedAtGreaterThanEqual(SessionStatus status, Instant from);

    long countByFlaggedTrueAndStartedAtGreaterThanEqual(Instant from);

    @Query("select coalesce(sum(s.durationSeconds), 0) from TrainingSession s "
            + "where s.trainer.id = :trainerId and s.status = com.airexon.trainertrack.session.SessionStatus.COMPLETED "
            + "and s.startedAt >= :from")
    long sumCompletedSecondsForTrainerSince(Long trainerId, Instant from);
}
