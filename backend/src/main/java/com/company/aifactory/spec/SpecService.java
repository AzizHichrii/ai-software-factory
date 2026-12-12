package com.company.aifactory.spec;

import com.company.aifactory.agent.architecture.ArchitectureSpecification;
import com.company.aifactory.agent.database.DatabaseArtifacts;
import com.company.aifactory.agent.database.DatabaseSpecValidator;
import com.company.aifactory.agent.database.DatabaseSpecification;
import com.company.aifactory.agent.requirements.RequirementsSpecification;
import com.company.aifactory.audit.AuditService;
import com.company.aifactory.exception.ApiException;
import com.company.aifactory.project.Project;
import com.company.aifactory.project.ProjectAccess;
import com.company.aifactory.security.CurrentUser;
import com.company.aifactory.shared.Json;
import com.company.aifactory.spec.SpecDtos.EditRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Versioning, editing and human validation of requirements, architecture and data model. */
@Service
public class SpecService {

    private final RequirementRepository requirements;
    private final ArchitectureRepository architectures;
    private final DatabaseDesignRepository designs;
    private final ApprovalRepository approvals;
    private final ProjectAccess access;
    private final AuditService audit;

    public SpecService(RequirementRepository requirements, ArchitectureRepository architectures,
                       DatabaseDesignRepository designs, ApprovalRepository approvals, ProjectAccess access,
                       AuditService audit) {
        this.requirements = requirements;
        this.architectures = architectures;
        this.designs = designs;
        this.approvals = approvals;
        this.access = access;
        this.audit = audit;
    }

    @SuppressWarnings("unchecked")
    public <T extends SpecDocument> SpecRepository<T> repo(DocKind kind) {
        return (SpecRepository<T>) switch (kind) {
            case REQUIREMENTS -> requirements;
            case ARCHITECTURE -> architectures;
            case DATABASE -> designs;
        };
    }

    public SpecDocument newInstance(DocKind kind) {
        return switch (kind) {
            case REQUIREMENTS -> new Requirement();
            case ARCHITECTURE -> new Architecture();
            case DATABASE -> new DatabaseDesign();
        };
    }

    public int nextVersion(DocKind kind, UUID projectId) {
        return repo(kind).findFirstByProjectIdOrderByVersionDesc(projectId).map(d -> d.getVersion() + 1).orElse(1);
    }

    public Optional<SpecDocument> latest(DocKind kind, UUID projectId) {
        return repo(kind).findFirstByProjectIdOrderByVersionDesc(projectId).map(d -> (SpecDocument) d);
    }

    public Optional<SpecDocument> latestApproved(DocKind kind, UUID projectId) {
        return repo(kind).findFirstByProjectIdAndStatusOrderByVersionDesc(projectId, SpecDocument.Status.APPROVED)
                .map(d -> (SpecDocument) d);
    }

    @Transactional
    public SpecDocument save(DocKind kind, SpecDocument doc) {
        return repo(kind).save(doc);
    }

    @Transactional(readOnly = true)
    public List<SpecDocument> versions(DocKind kind, UUID projectId) {
        access.requireAccessible(projectId);
        return repo(kind).findByProjectIdOrderByVersionDesc(projectId).stream().map(d -> (SpecDocument) d).toList();
    }

    @Transactional(readOnly = true)
    public SpecDocument get(DocKind kind, UUID id) {
        SpecDocument d = repo(kind).findById(id).orElseThrow(() -> ApiException.notFound(kind.name().toLowerCase()));
        access.requireAccessible(d.getProjectId());
        return d;
    }

    /** Creates a new USER version from an edit; the previous version and its raw output are kept. */
    @Transactional
    public SpecDocument edit(DocKind kind, UUID id, EditRequest request) {
        SpecDocument parent = get(kind, id);
        Project project = access.requireWritable(parent.getProjectId());
        if (request.content() == null && request.structuredContent() == null) {
            throw ApiException.badRequest("Nothing to update");
        }
        SpecDocument doc = newInstance(kind);
        doc.setProjectId(parent.getProjectId());
        doc.setVersion(nextVersion(kind, parent.getProjectId()));
        doc.setParentVersion(parent.getVersion());
        doc.setSource(SpecDocument.Source.USER);
        doc.setStatus(SpecDocument.Status.PENDING_APPROVAL);
        doc.setCreatedBy(CurrentUser.id());
        if (request.structuredContent() != null) {
            applyStructured(kind, doc, request.structuredContent(), project.getName());
        } else {
            doc.setStructuredContent(parent.getStructuredContent());
            copyDerived(parent, doc);
        }
        if (request.content() != null) doc.setContent(request.content());
        SpecDocument saved = repo(kind).save(cast(doc));
        audit.record(CurrentUser.id(), kind + "_EDITED", kind.name(), saved.getId(), "v" + saved.getVersion());
        return saved;
    }

    @Transactional
    public SpecDocument approve(DocKind kind, UUID id, String comment) {
        SpecDocument doc = get(kind, id);
        access.requireWritable(doc.getProjectId());
        ensureLatest(kind, doc);
        if (doc.getStatus() != SpecDocument.Status.PENDING_APPROVAL && doc.getStatus() != SpecDocument.Status.NEEDS_INPUT) {
            throw ApiException.conflict("Only a version waiting for validation can be approved");
        }
        if (kind != DocKind.REQUIREMENTS) {
            DocKind previous = DocKind.values()[kind.ordinal() - 1];
            if (latestApproved(previous, doc.getProjectId()).isEmpty()) {
                throw ApiException.conflict(previous + " must be approved first");
            }
        }
        // Earlier approved versions of the same deliverable are superseded.
        latestApproved(kind, doc.getProjectId()).ifPresent(old -> {
            old.setStatus(SpecDocument.Status.OBSOLETE);
            repo(kind).save(cast(old));
        });
        doc.setStatus(SpecDocument.Status.APPROVED);
        repo(kind).save(cast(doc));
        markDependentsObsolete(kind, doc.getProjectId());
        record(doc, kind, Approval.Decision.APPROVED, comment);
        return doc;
    }

    @Transactional
    public SpecDocument reject(DocKind kind, UUID id, String comment) {
        SpecDocument doc = get(kind, id);
        access.requireWritable(doc.getProjectId());
        ensureLatest(kind, doc);
        if (doc.getStatus() == SpecDocument.Status.APPROVED || doc.getStatus() == SpecDocument.Status.OBSOLETE) {
            throw ApiException.conflict("This version can no longer be rejected");
        }
        doc.setStatus(SpecDocument.Status.REJECTED);
        repo(kind).save(cast(doc));
        record(doc, kind, Approval.Decision.REJECTED, comment);
        return doc;
    }

    public List<Approval> approvals(UUID targetId) {
        return approvals.findByTargetIdOrderByCreatedAtDesc(targetId);
    }

    /** Downstream deliverables built on an older version become potentially obsolete (2.4). */
    private void markDependentsObsolete(DocKind kind, UUID projectId) {
        for (DocKind k : DocKind.values()) {
            if (k.ordinal() <= kind.ordinal()) continue;
            for (SpecDocument d : repo(k).findByProjectIdOrderByVersionDesc(projectId)) {
                if (d.getStatus() != SpecDocument.Status.OBSOLETE && d.getStatus() != SpecDocument.Status.REJECTED) {
                    d.setStatus(SpecDocument.Status.OBSOLETE);
                    repo(k).save(cast(d));
                }
            }
        }
    }

    private void ensureLatest(DocKind kind, SpecDocument doc) {
        latest(kind, doc.getProjectId()).filter(l -> l.getVersion() != doc.getVersion()).ifPresent(l -> {
            throw ApiException.conflict("A newer version (v" + l.getVersion() + ") exists");
        });
    }

    private void record(SpecDocument doc, DocKind kind, Approval.Decision decision, String comment) {
        Approval a = new Approval();
        a.setProjectId(doc.getProjectId());
        a.setTargetType(kind.name());
        a.setTargetId(doc.getId());
        a.setVersion(doc.getVersion());
        a.setReviewerId(CurrentUser.id());
        a.setDecision(decision);
        a.setComment(comment);
        approvals.save(a);
        audit.record(CurrentUser.id(), kind + "_" + decision, kind.name(), doc.getId(), "v" + doc.getVersion());
    }

    /** Re-validates user JSON with the same schema rules as the agent output. */
    private void applyStructured(DocKind kind, SpecDocument doc, String json, String projectName) {
        try {
            switch (kind) {
                case REQUIREMENTS -> {
                    RequirementsSpecification s = Json.read(json, RequirementsSpecification.class);
                    failIfInvalid(s.validate());
                    doc.setStructuredContent(Json.pretty(s));
                    doc.setContent(s.toMarkdown(projectName));
                }
                case ARCHITECTURE -> {
                    ArchitectureSpecification s = Json.read(json, ArchitectureSpecification.class);
                    failIfInvalid(s.validate());
                    doc.setStructuredContent(Json.pretty(s));
                    doc.setContent(s.toMarkdown(projectName));
                    ((Architecture) doc).setDiagramSource(s.componentDiagram());
                }
                case DATABASE -> {
                    DatabaseSpecification s = Json.read(json, DatabaseSpecification.class).normalized();
                    failIfInvalid(DatabaseSpecValidator.validate(s));
                    doc.setStructuredContent(Json.pretty(s));
                    doc.setContent(DatabaseArtifacts.dataDictionary(s, projectName));
                    ((DatabaseDesign) doc).setSqlContent(DatabaseArtifacts.postgresSql(s));
                    ((DatabaseDesign) doc).setErdSource(DatabaseArtifacts.mermaidErd(s));
                }
            }
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest(e.getMessage());
        }
    }

    private static void failIfInvalid(List<String> errors) {
        if (!errors.isEmpty()) throw ApiException.badRequest("Invalid content: " + String.join("; ", errors));
    }

    private static void copyDerived(SpecDocument from, SpecDocument to) {
        if (from instanceof Architecture a && to instanceof Architecture b) b.setDiagramSource(a.getDiagramSource());
        if (from instanceof DatabaseDesign a && to instanceof DatabaseDesign b) {
            b.setSqlContent(a.getSqlContent());
            b.setErdSource(a.getErdSource());
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends SpecDocument> T cast(SpecDocument d) {
        return (T) d;
    }
}
