package com.company.aifactory.workflow;

import com.company.aifactory.agent.common.AgentType;
import com.company.aifactory.spec.SpecDtos.GenerateRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class WorkflowController {

    public record WorkflowResponse(UUID id, UUID projectId, String status, String currentStep, int correctionAttempts,
                                   String message, Instant startedAt, Instant completedAt) {
        public static WorkflowResponse from(Workflow w) {
            return new WorkflowResponse(w.getId(), w.getProjectId(), w.getStatus().name(),
                    w.getCurrentStep() == null ? null : w.getCurrentStep().name(), w.getCorrectionAttempts(),
                    w.getMessage(), w.getStartedAt(), w.getCompletedAt());
        }
    }

    public record ExecutionResponse(UUID id, UUID workflowId, String agentType, String status, String inputSummary,
                                    String outputSummary, String warnings, String errorMessage, String modelName,
                                    String promptVersion, Integer tokensInput, Integer tokensOutput, Long durationMs,
                                    int attempt, Instant startedAt, Instant completedAt) {
        public static ExecutionResponse from(AgentExecution e) {
            return new ExecutionResponse(e.getId(), e.getWorkflowId(), e.getAgentType().name(), e.getStatus().name(),
                    e.getInputSummary(), e.getOutputSummary(), e.getWarnings(), e.getErrorMessage(), e.getModelName(),
                    e.getPromptVersion(), e.getTokensInput(), e.getTokensOutput(), e.getDurationMs(), e.getAttempt(),
                    e.getStartedAt(), e.getCompletedAt());
        }
    }

    private final WorkflowService service;

    public WorkflowController(WorkflowService service) {
        this.service = service;
    }

    @PostMapping("/projects/{projectId}/workflows")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public WorkflowResponse start(@PathVariable UUID projectId) {
        return WorkflowResponse.from(service.start(projectId));
    }

    @GetMapping("/projects/{projectId}/workflows")
    public List<WorkflowResponse> list(@PathVariable UUID projectId) {
        return service.forProject(projectId).stream().map(WorkflowResponse::from).toList();
    }

    @GetMapping("/workflows/{id}")
    public WorkflowResponse get(@PathVariable UUID id) {
        return WorkflowResponse.from(service.get(id));
    }

    @GetMapping("/workflows/{id}/executions")
    public List<ExecutionResponse> executions(@PathVariable UUID id) {
        return service.executions(id).stream().map(ExecutionResponse::from).toList();
    }

    @PostMapping("/workflows/{id}/cancel")
    public WorkflowResponse cancel(@PathVariable UUID id) {
        return WorkflowResponse.from(service.cancel(id));
    }

    @PostMapping("/executions/{id}/retry")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public WorkflowResponse retry(@PathVariable UUID id) {
        return WorkflowResponse.from(service.retry(id));
    }

    @PostMapping("/projects/{projectId}/code/generate")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public WorkflowResponse generateCode(@PathVariable UUID projectId) {
        return WorkflowResponse.from(service.runStep(projectId, AgentType.CODE_GENERATION, null));
    }

    @PostMapping("/projects/{projectId}/tests/run")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public WorkflowResponse runTests(@PathVariable UUID projectId) {
        return WorkflowResponse.from(service.runStep(projectId, AgentType.TESTING, null));
    }

    @PostMapping("/projects/{projectId}/review")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public WorkflowResponse review(@PathVariable UUID projectId, @RequestBody(required = false) GenerateRequest request) {
        return WorkflowResponse.from(service.runStep(projectId, AgentType.REVIEW, null));
    }
}
