package com.airexon.trainertrack.branch;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface BranchRepository extends JpaRepository<Branch, Long>, JpaSpecificationExecutor<Branch> {

    boolean existsByCodeIgnoreCase(String code);

    Optional<Branch> findByCodeIgnoreCase(String code);

    Optional<Branch> findByQrToken(String qrToken);

    List<Branch> findByActiveTrueOrderByNameAsc();

    long countByActiveTrue();
}
