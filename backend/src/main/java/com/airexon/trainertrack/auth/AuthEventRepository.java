package com.airexon.trainertrack.auth;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface AuthEventRepository extends JpaRepository<AuthEvent, Long>, JpaSpecificationExecutor<AuthEvent> {

    @Override
    @EntityGraph(attributePaths = {"user"})
    Page<AuthEvent> findAll(Specification<AuthEvent> spec, Pageable pageable);
}
