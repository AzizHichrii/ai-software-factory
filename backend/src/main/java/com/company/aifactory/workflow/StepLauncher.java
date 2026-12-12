package com.company.aifactory.workflow;

import com.company.aifactory.agent.common.AgentType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Runs workflow steps off the HTTP thread: requests return immediately with the workflow id (10.9). */
@Component
public class StepLauncher {

    private final WorkflowEngine engine;

    public StepLauncher(WorkflowEngine engine) {
        this.engine = engine;
    }

    @Async("agentExecutor")
    public void launch(UUID workflowId, AgentType step, String feedback) {
        engine.executeChain(workflowId, step, feedback);
    }
}
