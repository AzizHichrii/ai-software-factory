package com.company.aifactory.agent.common;

import com.company.aifactory.project.Project;
import com.company.aifactory.workflow.AgentExecution;
import com.company.aifactory.workflow.Workflow;

import java.util.UUID;

/** What an agent receives: the project, its workflow, its own execution record and optional user instructions. */
public record AgentContext(Project project, Workflow workflow, AgentExecution execution, UUID userId, String feedback) {

    public String feedbackOrEmpty() {
        return feedback == null ? "" : feedback;
    }
}
