package com.company.aifactory.review;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReviewReportRepository extends JpaRepository<ReviewReport, UUID> {
    List<ReviewReport> findByProjectIdOrderByCreatedAtDesc(UUID projectId);

    Optional<ReviewReport> findFirstByProjectIdOrderByCreatedAtDesc(UUID projectId);
}
