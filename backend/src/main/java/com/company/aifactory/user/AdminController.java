package com.company.aifactory.user;

import com.company.aifactory.audit.AuditService;
import com.company.aifactory.exception.ApiException;
import com.company.aifactory.llm.LlmCallRepository;
import com.company.aifactory.llm.LlmService;
import com.company.aifactory.llm.PromptRegistry;
import com.company.aifactory.project.ProjectRepository;
import com.company.aifactory.rag.KnowledgeDocumentRepository;
import com.company.aifactory.security.CurrentUser;
import com.company.aifactory.user.UserDtos.*;
import com.company.aifactory.workflow.Workflow;
import com.company.aifactory.workflow.WorkflowRepository;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Administration (A.3): users, roles, usage figures without exposing any secret. */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final UserRepository users;
    private final ProjectRepository projects;
    private final WorkflowRepository workflows;
    private final LlmCallRepository llmCalls;
    private final KnowledgeDocumentRepository documents;
    private final LlmService llm;
    private final PromptRegistry prompts;
    private final AuditService audit;

    public AdminController(UserRepository users, ProjectRepository projects, WorkflowRepository workflows,
                           LlmCallRepository llmCalls, KnowledgeDocumentRepository documents, LlmService llm,
                           PromptRegistry prompts, AuditService audit) {
        this.users = users;
        this.projects = projects;
        this.workflows = workflows;
        this.llmCalls = llmCalls;
        this.documents = documents;
        this.llm = llm;
        this.prompts = prompts;
        this.audit = audit;
    }

    @GetMapping("/users")
    public List<UserResponse> list() {
        return users.findAll(Sort.by("createdAt")).stream().map(UserResponse::from).toList();
    }

    @PatchMapping("/users/{id}")
    @Transactional
    public UserResponse update(@PathVariable UUID id, @Valid @RequestBody AdminUpdateUserRequest request) {
        User user = users.findById(id).orElseThrow(() -> ApiException.notFound("User"));
        if (user.getId().equals(CurrentUser.id())) throw ApiException.badRequest("You cannot change your own account here");
        if (request.enabled() != null) user.setEnabled(request.enabled());
        if (request.role() != null) user.setRole(User.Role.valueOf(request.role()));
        audit.record(CurrentUser.id(), "ADMIN_USER_UPDATED", "USER", id, "enabled=" + user.isEnabled() + ", role=" + user.getRole());
        return UserResponse.from(users.save(user));
    }

    @GetMapping("/stats")
    public AdminStats stats() {
        return new AdminStats(users.count(), projects.count(), workflows.count(),
                workflows.countByStatus(Workflow.Status.COMPLETED), llmCalls.count(), llmCalls.countByStatus("FAILED"),
                llmCalls.sumTokensInput(), llmCalls.sumTokensOutput(), documents.count());
    }

    @GetMapping("/llm")
    public Map<String, Object> llmSettings() {
        return Map.of("provider", llm.provider(), "model", llm.model(), "prompts", prompts.versions());
    }
}
