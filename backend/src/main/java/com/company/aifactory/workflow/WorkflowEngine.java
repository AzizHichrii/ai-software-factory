package com.company.aifactory.workflow;

import com.company.aifactory.agent.common.*;
import com.company.aifactory.artifact.ArtifactService;
import com.company.aifactory.config.AppProperties;
import com.company.aifactory.execution.TestResult;
import com.company.aifactory.execution.TestResultRepository;
import com.company.aifactory.llm.LlmException;
import com.company.aifactory.project.Project;
import com.company.aifactory.project.ProjectRepository;
import com.company.aifactory.shared.Json;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Agent Orchestrator (section 4.2): runs a step, records its execution, applies the state transition and
 * chains automatic steps until a human validation gate, an error or the end of the workflow.
 * Agents never change the workflow state themselves.
 */
@Component
public class WorkflowEngine {

    private static final Logger log = LoggerFactory.getLogger(WorkflowEngine.class);

    private final Map<AgentType, Agent> agents;
    private final WorkflowRepository workflows;
    private final AgentExecutionRepository executions;
    private final ProjectRepository projects;
    private final TestResultRepository testResults;
    private final ArtifactService artifacts;
    private final int maxCorrections;

    public WorkflowEngine(List<Agent> agents, WorkflowRepository workflows, AgentExecutionRepository executions,
                          ProjectRepository projects, TestResultRepository testResults, ArtifactService artifacts,
                          AppProperties properties) {
        this.agents = agents.stream().collect(Collectors.toMap(Agent::type, Function.identity()));
        this.workflows = workflows;
        this.executions = executions;
        this.projects = projects;
        this.testResults = testResults;
        this.artifacts = artifacts;
        this.maxCorrections = properties.workflow().maxCorrectionAttempts();
    }

    public void executeChain(UUID workflowId, AgentType first, String feedback) {
        AgentType next = first;
        String instructions = feedback;
        while (next != null) {
            Workflow wf = workflows.findById(workflowId).orElse(null);
            if (wf == null || wf.getStatus() == Workflow.Status.CANCELLED) return;
            next = executeStep(wf, next, instructions);
            instructions = null;
        }
    }

    AgentType executeStep(Workflow wf, AgentType type, String feedback) {
        Project project = projects.findById(wf.getProjectId()).orElseThrow();
        Agent agent = agents.get(type);
        AgentExecution exec = new AgentExecution();
        exec.setWorkflowId(wf.getId());
        exec.setProjectId(project.getId());
        exec.setAgentType(type);
        exec.setStatus(AgentExecution.Status.RUNNING);
        exec.setStartedAt(Instant.now());
        exec.setAttempt((int) executions.countByWorkflowIdAndAgentType(wf.getId(), type) + 1);
        exec.setInputSummary(inputSummary(type, project, feedback));
        executions.save(exec);
        wf.setCurrentStep(type);
        wf.setStatus(Workflow.Status.RUNNING);
        wf.setMessage(null);
        workflows.save(wf);
        updateProject(project, Project.Status.IN_PROGRESS);

        AgentOutcome outcome;
        try {
            outcome = agent.run(new AgentContext(project, wf, exec, wf.getCreatedBy(), feedback));
        } catch (AgentException | LlmException e) {
            return fail(wf, exec, project, e.getMessage());
        } catch (RuntimeException e) {
            log.error("Agent {} crashed", type, e);
            return fail(wf, exec, project, "Unexpected error in " + type + " (" + e.getClass().getSimpleName() + ")");
        }

        Workflow current = workflows.findById(wf.getId()).orElse(wf);
        complete(exec, outcome, type.requiresApproval() && !outcome.needsInput()
                ? AgentExecution.Status.WAITING_FOR_APPROVAL : AgentExecution.Status.COMPLETED);
        if (current.getStatus() == Workflow.Status.CANCELLED) {
            exec.setStatus(AgentExecution.Status.CANCELLED);
            executions.save(exec);
            return null;
        }
        return transition(current, project, type, outcome);
    }

    private AgentType transition(Workflow wf, Project project, AgentType type, AgentOutcome outcome) {
        switch (type) {
            case REQUIREMENTS, ARCHITECTURE, DATABASE -> {
                if (outcome.needsInput()) {
                    pause(wf, project, Workflow.Status.WAITING_FOR_INPUT,
                            "More information is needed: answer the open questions and regenerate the requirements");
                } else {
                    pause(wf, project, Workflow.Status.WAITING_FOR_APPROVAL, "Waiting for validation of the " + type.name().toLowerCase(Locale.ROOT));
                }
                return null;
            }
            case CODE_GENERATION -> {
                return AgentType.TESTING;
            }
            case TESTING -> {
                revertIfCorrectionDegraded(wf, project);
                return AgentType.REVIEW;
            }
            case REVIEW -> {
                String decision = String.valueOf(outcome.data().get("decision"));
                boolean testFailure = testResults.findFirstByProjectIdOrderByCreatedAtDesc(project.getId())
                        .map(t -> t.getStatus() == TestResult.Status.FAILED).orElse(false);
                if ("NEEDS_REVISION".equals(decision) && outcome.flag("correctable") && testFailure
                        && wf.getCorrectionAttempts() < maxCorrections) {
                    wf.setCorrectionAttempts(wf.getCorrectionAttempts() + 1);
                    workflows.save(wf);
                    return AgentType.CORRECTION;
                }
                finish(wf, project, decision);
                return null;
            }
            case CORRECTION -> {
                if (outcome.flag("applied")) return AgentType.TESTING;
                finish(wf, project, "NEEDS_REVISION");
                wf.setMessage("Review: NEEDS_REVISION — automatic correction could not fix the problem. " + outcome.summary());
                workflows.save(wf);
                return null;
            }
        }
        return null;
    }

    /** J.3: if the corrected version tests worse than the version before correction, go back to it. */
    private void revertIfCorrectionDegraded(Workflow wf, Project project) {
        List<TestResult> results = testResults.findByProjectIdOrderByCreatedAtDesc(project.getId());
        List<AgentExecution> history = executions.findByWorkflowIdOrderByStartedAtAsc(wf.getId());
        boolean afterCorrection = history.size() >= 2
                && history.get(history.size() - 2).getAgentType() == AgentType.CORRECTION;
        if (!afterCorrection || results.size() < 2) return;
        TestResult now = results.get(0);
        TestResult before = results.get(1);
        boolean worse = (before.isBackendCompiled() && !now.isBackendCompiled()) || now.getPassedTests() < before.getPassedTests();
        if (!worse) return;
        int restored = artifacts.deriveVersion(project.getId(), null, before.getCodeVersion(), List.of(), "REVERT");
        TestResult copy = new TestResult();
        copy.setProjectId(before.getProjectId());
        copy.setExecutionId(before.getExecutionId());
        copy.setCodeVersion(restored);
        copy.setStatus(before.getStatus());
        copy.setBackendCompiled(before.isBackendCompiled());
        copy.setFrontendBuilt(before.getFrontendBuilt());
        copy.setTotalTests(before.getTotalTests());
        copy.setPassedTests(before.getPassedTests());
        copy.setFailedTests(before.getFailedTests());
        copy.setSkippedTests(before.getSkippedTests());
        copy.setDurationMs(before.getDurationMs());
        copy.setDetails(before.getDetails());
        copy.setLogs("[restored from code v" + before.getCodeVersion() + " after a degrading correction]\n" + before.getLogs());
        testResults.save(copy);
        wf.setMessage("The correction degraded the results: code restored as v" + restored);
        workflows.save(wf);
    }

    private void finish(Workflow wf, Project project, String decision) {
        boolean approved = decision.startsWith("APPROVED");
        wf.setStatus(Workflow.Status.COMPLETED);
        wf.setCompletedAt(Instant.now());
        wf.setMessage("Review decision: " + decision);
        workflows.save(wf);
        updateProject(project, approved ? Project.Status.COMPLETED : Project.Status.FAILED);
    }

    private void pause(Workflow wf, Project project, Workflow.Status status, String message) {
        wf.setStatus(status);
        wf.setMessage(message);
        workflows.save(wf);
        updateProject(project, Project.Status.WAITING_FOR_APPROVAL);
    }

    private AgentType fail(Workflow wf, AgentExecution exec, Project project, String message) {
        exec.setStatus(AgentExecution.Status.FAILED);
        exec.setErrorMessage(message);
        exec.setCompletedAt(Instant.now());
        exec.setDurationMs(Duration.between(exec.getStartedAt(), exec.getCompletedAt()).toMillis());
        executions.save(exec);
        Workflow current = workflows.findById(wf.getId()).orElse(wf);
        if (current.getStatus() != Workflow.Status.CANCELLED) {
            current.setStatus(Workflow.Status.FAILED);
            current.setMessage(exec.getAgentType() + " failed: " + message);
            current.setCompletedAt(Instant.now());
            workflows.save(current);
            updateProject(project, Project.Status.FAILED);
        }
        return null;
    }

    private void complete(AgentExecution exec, AgentOutcome outcome, AgentExecution.Status status) {
        exec.setStatus(status);
        exec.setCompletedAt(Instant.now());
        exec.setDurationMs(Duration.between(exec.getStartedAt(), exec.getCompletedAt()).toMillis());
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("summary", outcome.summary());
        outcome.data().forEach((k, v) -> { if (!k.equals("plan")) output.put(k, v); });
        exec.setOutputSummary(Json.write(output));
        exec.setWarnings(Json.write(outcome.warnings()));
        exec.setModelName(outcome.model());
        exec.setPromptVersion(outcome.promptVersion());
        exec.setTokensInput(outcome.tokensInput());
        exec.setTokensOutput(outcome.tokensOutput());
        executions.save(exec);
    }

    private void updateProject(Project project, Project.Status status) {
        Project fresh = projects.findById(project.getId()).orElse(project);
        if (fresh.getStatus() == Project.Status.ARCHIVED) return;
        fresh.setStatus(status);
        projects.save(fresh);
    }

    private static String inputSummary(AgentType type, Project project, String feedback) {
        String base = switch (type) {
            case REQUIREMENTS -> "Business need (" + project.getInitialPrompt().length() + " chars)";
            case ARCHITECTURE -> "Latest approved requirements";
            case DATABASE -> "Approved requirements + architecture";
            case CODE_GENERATION -> "Approved data model + templates";
            case TESTING -> "Latest code version";
            case REVIEW -> "Specifications, code, test results";
            case CORRECTION -> "Failing test log + suspected file";
        };
        return feedback == null || feedback.isBlank() ? base : base + " + user instructions";
    }
}
