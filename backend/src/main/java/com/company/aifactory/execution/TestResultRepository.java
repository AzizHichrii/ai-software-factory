package com.company.aifactory.execution;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TestResultRepository extends JpaRepository<TestResult, UUID> {
    List<TestResult> findByProjectIdOrderByCreatedAtDesc(UUID projectId);

    Optional<TestResult> findFirstByProjectIdOrderByCreatedAtDesc(UUID projectId);
}
