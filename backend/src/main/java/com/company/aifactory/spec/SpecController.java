package com.company.aifactory.spec;

import com.company.aifactory.agent.common.AgentType;
import com.company.aifactory.spec.SpecDtos.*;
import com.company.aifactory.workflow.WorkflowController.WorkflowResponse;
import com.company.aifactory.workflow.WorkflowService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Versioned deliverables: requirements, architecture and data model share the same lifecycle
 * (generate -> view -> edit -> approve/reject). Routes follow section 10.3 / 10.4.
 */
@RestController
@RequestMapping("/api")
public class SpecController {

    private static final Map<String, DocKind> COLLECTIONS = Map.of(
            "requirements", DocKind.REQUIREMENTS, "architecture", DocKind.ARCHITECTURE, "database-design", DocKind.DATABASE);
    private static final Map<String, DocKind> ITEMS = Map.of(
            "requirements", DocKind.REQUIREMENTS, "architectures", DocKind.ARCHITECTURE, "database-designs", DocKind.DATABASE);

    private final SpecService specs;
    private final WorkflowService workflows;

    public SpecController(SpecService specs, WorkflowService workflows) {
        this.specs = specs;
        this.workflows = workflows;
    }

    @PostMapping("/projects/{projectId}/{collection:requirements|architecture|database-design}/generate")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public WorkflowResponse generate(@PathVariable UUID projectId, @PathVariable String collection,
                                     @Valid @RequestBody(required = false) GenerateRequest request) {
        AgentType step = COLLECTIONS.get(collection).agent();
        return WorkflowResponse.from(workflows.runStep(projectId, step, request == null ? null : request.instructions()));
    }

    @GetMapping("/projects/{projectId}/{collection:requirements|architecture|database-design}")
    public List<SpecResponse> versions(@PathVariable UUID projectId, @PathVariable String collection) {
        DocKind kind = COLLECTIONS.get(collection);
        return specs.versions(kind, projectId).stream().map(d -> SpecResponse.from(kind, d)).toList();
    }

    @GetMapping("/{items:requirements|architectures|database-designs}/{id}")
    public SpecResponse get(@PathVariable String items, @PathVariable UUID id) {
        DocKind kind = ITEMS.get(items);
        return SpecResponse.from(kind, specs.get(kind, id));
    }

    @GetMapping("/{items:requirements|architectures|database-designs}/{id}/raw")
    public Map<String, String> raw(@PathVariable String items, @PathVariable UUID id) {
        SpecDocument d = specs.get(ITEMS.get(items), id);
        return Map.of("rawOutput", d.getRawOutput() == null ? "" : d.getRawOutput());
    }

    @PutMapping("/{items:requirements|architectures|database-designs}/{id}")
    public SpecResponse edit(@PathVariable String items, @PathVariable UUID id, @Valid @RequestBody EditRequest request) {
        DocKind kind = ITEMS.get(items);
        return SpecResponse.from(kind, specs.edit(kind, id, request));
    }

    @PostMapping("/{items:requirements|architectures|database-designs}/{id}/approve")
    public SpecResponse approve(@PathVariable String items, @PathVariable UUID id,
                                @Valid @RequestBody(required = false) DecisionRequest request) {
        DocKind kind = ITEMS.get(items);
        SpecDocument doc = specs.approve(kind, id, request == null ? null : request.comment());
        workflows.onApproved(doc.getProjectId(), kind);
        return SpecResponse.from(kind, doc);
    }

    @PostMapping("/{items:requirements|architectures|database-designs}/{id}/reject")
    public SpecResponse reject(@PathVariable String items, @PathVariable UUID id,
                               @Valid @RequestBody(required = false) DecisionRequest request) {
        DocKind kind = ITEMS.get(items);
        SpecDocument doc = specs.reject(kind, id, request == null ? null : request.comment());
        workflows.onRejected(doc.getProjectId(), kind);
        return SpecResponse.from(kind, doc);
    }

    @GetMapping("/{items:requirements|architectures|database-designs}/{id}/approvals")
    public List<Map<String, Object>> approvals(@PathVariable String items, @PathVariable UUID id) {
        specs.get(ITEMS.get(items), id);
        return specs.approvals(id).stream().map(a -> Map.<String, Object>of(
                "decision", a.getDecision().name(), "version", a.getVersion(), "reviewerId", a.getReviewerId(),
                "comment", a.getComment() == null ? "" : a.getComment(), "createdAt", a.getCreatedAt())).toList();
    }
}
