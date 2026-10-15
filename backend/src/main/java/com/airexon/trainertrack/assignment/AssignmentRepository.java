package com.airexon.trainertrack.assignment;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface AssignmentRepository extends JpaRepository<Assignment, Long>, JpaSpecificationExecutor<Assignment> {

    @Override
    @EntityGraph(attributePaths = {"trainer", "branch", "session"})
    Page<Assignment> findAll(Specification<Assignment> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"trainer", "branch", "session"})
    List<Assignment> findByTrainerIdAndDateOrderByStartTimeAscIdAsc(Long trainerId, LocalDate date);

    @EntityGraph(attributePaths = {"trainer", "branch", "session"})
    List<Assignment> findByTrainerIdAndDateBetweenOrderByDateAscStartTimeAscIdAsc(Long trainerId, LocalDate from,
            LocalDate to);
}
