package com.company.aifactory.project;

import com.company.aifactory.artifact.StorageService;
import com.company.aifactory.audit.AuditService;
import com.company.aifactory.exception.ApiException;
import com.company.aifactory.project.ProjectDtos.*;
import com.company.aifactory.security.CurrentUser;
import com.company.aifactory.shared.PageResponse;
import com.company.aifactory.workflow.Workflow;
import com.company.aifactory.workflow.WorkflowRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ProjectService {

    private final ProjectRepository projects;
    private final ProjectAccess access;
    private final WorkflowRepository workflows;
    private final AuditService audit;
    private final StorageService storage;

    public ProjectService(ProjectRepository projects, ProjectAccess access, WorkflowRepository workflows,
                          AuditService audit, StorageService storage) {
        this.projects = projects;
        this.access = access;
        this.workflows = workflows;
        this.audit = audit;
        this.storage = storage;
    }

    @Transactional
    public ProjectResponse create(CreateProjectRequest request) {
        Project p = new Project();
        p.setOwnerId(CurrentUser.id());
        p.setName(request.name().trim());
        p.setDescription(request.description());
        p.setInitialPrompt(request.initialPrompt().trim());
        p.setAppType(request.appType());
        if (request.targetStack() != null && !request.targetStack().isBlank()) p.setTargetStack(request.targetStack());
        if (request.language() != null) p.setLanguage(request.language());
        projects.save(p);
        audit.record(p.getOwnerId(), "PROJECT_CREATED", "PROJECT", p.getId(), p.getName());
        return toResponse(p);
    }

    @Transactional(readOnly = true)
    public PageResponse<ProjectResponse> list(String q, Project.Status status, int page, int size) {
        String query = (q == null || q.isBlank()) ? null : q.trim();
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "updatedAt"));
        return PageResponse.of(projects.search(CurrentUser.id(), query, status, pageable), this::toResponse);
    }

    @Transactional(readOnly = true)
    public ProjectResponse get(UUID id) {
        return toResponse(access.requireAccessible(id));
    }

    @Transactional
    public ProjectResponse update(UUID id, UpdateProjectRequest request) {
        Project p = access.requireWritable(id);
        p.setName(request.name().trim());
        p.setDescription(request.description());
        p.setInitialPrompt(request.initialPrompt().trim());
        p.setAppType(request.appType());
        if (request.language() != null) p.setLanguage(request.language());
        audit.record(CurrentUser.id(), "PROJECT_UPDATED", "PROJECT", id, null);
        return toResponse(projects.save(p));
    }

    @Transactional
    public ProjectResponse archive(UUID id) {
        Project p = access.requireAccessible(id);
        ensureNotRunning(id);
        p.setStatus(Project.Status.ARCHIVED);
        audit.record(CurrentUser.id(), "PROJECT_ARCHIVED", "PROJECT", id, null);
        return toResponse(projects.save(p));
    }

    /** Hard delete: allowed only when no workflow is running. Generated files are removed too. */
    @Transactional
    public void delete(UUID id) {
        Project p = access.requireAccessible(id);
        ensureNotRunning(id);
        projects.delete(p);
        storage.deleteProjectFiles(id);
        audit.record(CurrentUser.id(), "PROJECT_DELETED", "PROJECT", id, p.getName());
    }

    @Transactional(readOnly = true)
    public DashboardResponse dashboard() {
        UUID owner = CurrentUser.id();
        List<ProjectResponse> recent = projects.search(owner, null, null,
                PageRequest.of(0, 5, Sort.by(Sort.Direction.DESC, "updatedAt"))).map(this::toResponse).getContent();
        List<Map<String, Object>> activity = audit.recent(owner, 10).stream().map(a -> {
            Map<String, Object> m = new HashMap<>();
            m.put("action", a.getAction());
            m.put("targetId", a.getTargetId());
            m.put("details", a.getDetails());
            m.put("createdAt", a.getCreatedAt());
            return m;
        }).toList();
        return new DashboardResponse(projects.countByOwnerId(owner),
                projects.countByOwnerIdAndStatus(owner, Project.Status.IN_PROGRESS),
                projects.countByOwnerIdAndStatus(owner, Project.Status.WAITING_FOR_APPROVAL),
                projects.countByOwnerIdAndStatus(owner, Project.Status.COMPLETED),
                projects.countByOwnerIdAndStatus(owner, Project.Status.FAILED),
                recent, activity);
    }

    private void ensureNotRunning(UUID projectId) {
        workflows.findFirstByProjectIdOrderByStartedAtDesc(projectId)
                .filter(w -> w.getStatus() == Workflow.Status.RUNNING)
                .ifPresent(w -> { throw ApiException.conflict("Cancel the running workflow first"); });
    }

    private ProjectResponse toResponse(Project p) {
        return workflows.findFirstByProjectIdOrderByStartedAtDesc(p.getId())
                .map(w -> ProjectResponse.from(p, w.getId(),
                        w.getCurrentStep() == null ? null : w.getCurrentStep().name(), w.getStatus().name()))
                .orElseGet(() -> ProjectResponse.from(p, null, null, null));
    }
}
