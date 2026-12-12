package com.company.aifactory.workflow;

import com.company.aifactory.agent.common.AgentType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AgentExecutionRepository extends JpaRepository<AgentExecution, UUID> {
    List<AgentExecution> findByWorkflowIdOrderByStartedAtAsc(UUID workflowId);

    List<AgentExecution> findTop20ByProjectIdOrderByStartedAtDesc(UUID projectId);

    Optional<AgentExecution> findFirstByProjectIdAndAgentTypeOrderByStartedAtDesc(UUID projectId, AgentType type);

    long countByWorkflowIdAndAgentType(UUID workflowId, AgentType type);
}
