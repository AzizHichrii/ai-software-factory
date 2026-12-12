package com.company.aifactory.workflow;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkflowRepository extends JpaRepository<Workflow, UUID> {
    Optional<Workflow> findFirstByProjectIdOrderByStartedAtDesc(UUID projectId);

    List<Workflow> findByProjectIdOrderByStartedAtDesc(UUID projectId);

    long countByStatus(Workflow.Status status);
}
