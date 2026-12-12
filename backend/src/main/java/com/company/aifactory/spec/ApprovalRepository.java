package com.company.aifactory.spec;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ApprovalRepository extends JpaRepository<Approval, UUID> {
    List<Approval> findByTargetIdOrderByCreatedAtDesc(UUID targetId);

    List<Approval> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
}
