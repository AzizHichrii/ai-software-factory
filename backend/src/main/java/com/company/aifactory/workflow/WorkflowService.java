package com.company.aifactory.workflow;

import com.company.aifactory.agent.common.AgentType;
import com.company.aifactory.artifact.ArtifactService;
import com.company.aifactory.audit.AuditService;
import com.company.aifactory.exception.ApiException;
import com.company.aifactory.project.Project;
import com.company.aifactory.project.ProjectAccess;
import com.company.aifactory.project.ProjectRepository;
import com.company.aifactory.security.CurrentUser;
import com.company.aifactory.spec.DocKind;
import com.company.aifactory.spec.SpecService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Public API of the orchestration: start, run a step, react to validations, cancel, retry. */
@Service
public class WorkflowService {

    private final WorkflowRepository workflows;
    private final AgentExecutionRepository executions;
    private final ProjectRepository projects;
    private final ProjectAccess access;
    private final SpecService specs;
    private final ArtifactService artifacts;
    private final StepLauncher launcher;
    private final AuditService audit;

    public WorkflowService(WorkflowRepository workflows, AgentExecutionRepository executions, ProjectRepository projects,
                           ProjectAccess access, SpecService specs, ArtifactService artifacts, StepLauncher launcher,
                           AuditService audit) {
        this.workflows = workflows;
        this.executions = executions;
        this.projects = projects;
        this.access = access;
        this.specs = specs;
        this.artifacts = artifacts;
        this.launcher = launcher;
        this.audit = audit;
    }

    /** Starts a full workflow from the requirements step. */
    @Transactional
    public Workflow start(UUID projectId) {
        Project project = access.requireWritable(projectId);
        workflows.findFirstByProjectIdOrderByStartedAtDesc(projectId)
                .filter(w -> !w.getStatus().isTerminal())
                .ifPresent(w -> { throw ApiException.conflict("A workflow is already active for this project"); });
        Workflow wf = newWorkflow(project);
        audit.record(CurrentUser.id(), "WORKFLOW_STARTED", "WORKFLOW", wf.getId(), project.getName());
        launchAfterCommit(wf.getId(), AgentType.REQUIREMENTS, null);
        return wf;
    }

    /** Runs (or re-runs) one step with optional user instructions; automatic steps then chain. */
    @Transactional
    public Workflow runStep(UUID projectId, AgentType step, String instructions) {
        Project project = access.requireWritable(projectId);
        checkPrerequisites(projectId, step);
        Workflow wf = workflows.findFirstByProjectIdOrderByStartedAtDesc(projectId).orElse(null);
        if (wf != null && wf.getStatus() == Workflow.Status.RUNNING) {
            throw ApiException.conflict("A step is already running for this project");
        }
        if (wf == null || wf.getStatus().isTerminal()) {
            wf = newWorkflow(project);
        } else {
            wf.setStatus(Workflow.Status.RUNNING);
            wf.setMessage(null);
            if (step == AgentType.TESTING || step == AgentType.CODE_GENERATION) wf.setCorrectionAttempts(0);
            workflows.save(wf);
        }
        audit.record(CurrentUser.id(), "STEP_LAUNCHED", "WORKFLOW", wf.getId(), step.name());
        launchAfterCommit(wf.getId(), step, instructions);
        return wf;
    }

    /** After a human approval, the workflow waiting on that step moves on to the next one. */
    @Transactional
    public void onApproved(UUID projectId, DocKind kind) {
        workflows.findFirstByProjectIdOrderByStartedAtDesc(projectId)
                .filter(w -> (w.getStatus() == Workflow.Status.WAITING_FOR_APPROVAL || w.getStatus() == Workflow.Status.WAITING_FOR_INPUT)
                        && w.getCurrentStep() == kind.agent())
                .ifPresent(w -> {
                    AgentType next = switch (kind) {
                        case REQUIREMENTS -> AgentType.ARCHITECTURE;
                        case ARCHITECTURE -> AgentType.DATABASE;
                        case DATABASE -> AgentType.CODE_GENERATION;
                    };
                    executions.findByWorkflowIdOrderByStartedAtAsc(w.getId()).stream()
                            .filter(e -> e.getAgentType() == kind.agent() && e.getStatus() == AgentExecution.Status.WAITING_FOR_APPROVAL)
                            .forEach(e -> {
                                e.setStatus(AgentExecution.Status.COMPLETED);
                                executions.save(e);
                            });
                    w.setStatus(Workflow.Status.RUNNING);
                    w.setMessage(null);
                    workflows.save(w);
                    launchAfterCommit(w.getId(), next, null);
                });
    }

    @Transactional
    public void onRejected(UUID projectId, DocKind kind) {
        workflows.findFirstByProjectIdOrderByStartedAtDesc(projectId)
                .filter(w -> !w.getStatus().isTerminal() && w.getStatus() != Workflow.Status.RUNNING)
                .ifPresent(w -> {
                    w.setStatus(Workflow.Status.WAITING_FOR_INPUT);
                    w.setMessage(kind.name().toLowerCase() + " rejected: add instructions and regenerate the step");
                    workflows.save(w);
                });
    }

    @Transactional
    public Workflow cancel(UUID workflowId) {
        Workflow wf = get(workflowId);
        access.requireWritable(wf.getProjectId());
        if (wf.getStatus().isTerminal()) throw ApiException.conflict("Workflow already finished");
        wf.setStatus(Workflow.Status.CANCELLED);
        wf.setCompletedAt(Instant.now());
        wf.setMessage("Cancelled by the user");
        workflows.save(wf);
        executions.findByWorkflowIdOrderByStartedAtAsc(workflowId).stream()
                .filter(e -> e.getStatus() == AgentExecution.Status.RUNNING || e.getStatus() == AgentExecution.Status.PENDING
                        || e.getStatus() == AgentExecution.Status.WAITING_FOR_APPROVAL)
                .forEach(e -> {
                    e.setStatus(AgentExecution.Status.CANCELLED);
                    e.setCompletedAt(Instant.now());
                    executions.save(e);
                });
        projects.findById(wf.getProjectId()).ifPresent(p -> {
            if (p.getStatus() != Project.Status.ARCHIVED) {
                p.setStatus(Project.Status.DRAFT);
                projects.save(p);
            }
        });
        audit.record(CurrentUser.id(), "WORKFLOW_CANCELLED", "WORKFLOW", workflowId, null);
        return wf;
    }

    /** Re-runs a failed or cancelled agent execution. */
    @Transactional
    public Workflow retry(UUID executionId) {
        AgentExecution exec = executions.findById(executionId).orElseThrow(() -> ApiException.notFound("Execution"));
        access.requireWritable(exec.getProjectId());
        if (exec.getStatus() != AgentExecution.Status.FAILED && exec.getStatus() != AgentExecution.Status.CANCELLED) {
            throw ApiException.conflict("Only a failed or cancelled execution can be retried");
        }
        exec.setStatus(AgentExecution.Status.RETRYING);
        executions.save(exec);
        return runStep(exec.getProjectId(), exec.getAgentType(), null);
    }

    @Transactional(readOnly = true)
    public Workflow get(UUID workflowId) {
        Workflow wf = workflows.findById(workflowId).orElseThrow(() -> ApiException.notFound("Workflow"));
        access.requireAccessible(wf.getProjectId());
        return wf;
    }

    @Transactional(readOnly = true)
    public List<AgentExecution> executions(UUID workflowId) {
        get(workflowId);
        return executions.findByWorkflowIdOrderByStartedAtAsc(workflowId);
    }

    @Transactional(readOnly = true)
    public List<Workflow> forProject(UUID projectId) {
        access.requireAccessible(projectId);
        return workflows.findByProjectIdOrderByStartedAtDesc(projectId);
    }

    private void checkPrerequisites(UUID projectId, AgentType step) {
        switch (step) {
            case ARCHITECTURE -> require(specs.latestApproved(DocKind.REQUIREMENTS, projectId).isPresent(), "Approve the requirements first");
            case DATABASE -> require(specs.latestApproved(DocKind.ARCHITECTURE, projectId).isPresent(), "Approve the architecture first");
            case CODE_GENERATION -> require(specs.latestApproved(DocKind.DATABASE, projectId).isPresent(), "Approve the data model first");
            case TESTING, REVIEW -> require(artifacts.latestVersion(projectId) > 0, "Generate the code first");
            case CORRECTION -> throw ApiException.badRequest("Corrections are triggered by the review only");
            default -> { }
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw ApiException.conflict(message);
    }

    private Workflow newWorkflow(Project project) {
        Workflow wf = new Workflow();
        wf.setProjectId(project.getId());
        wf.setStatus(Workflow.Status.RUNNING);
        wf.setCreatedBy(CurrentUser.id());
        workflows.save(wf);
        project.setStatus(Project.Status.IN_PROGRESS);
        projects.save(project);
        return wf;
    }

    /** The async step must only start once the workflow row is committed. */
    private void launchAfterCommit(UUID workflowId, AgentType step, String instructions) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    launcher.launch(workflowId, step, instructions);
                }
            });
        } else {
            launcher.launch(workflowId, step, instructions);
        }
    }
}
