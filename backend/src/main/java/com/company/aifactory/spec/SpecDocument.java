package com.company.aifactory.spec;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** Common fields of the versioned specification documents (requirements, architecture, data model). */
@MappedSuperclass
@Getter
@Setter
public abstract class SpecDocument {

    public enum Status { PENDING_APPROVAL, NEEDS_INPUT, APPROVED, REJECTED, OBSOLETE }

    public enum Source { AGENT, USER }

    @Id
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(nullable = false)
    private int version;

    /** Human-readable Markdown rendering. */
    @Column(columnDefinition = "text")
    private String content;

    /** Validated JSON matching the agent output schema. */
    @Column(name = "structured_content", columnDefinition = "text")
    private String structuredContent;

    /** Raw LLM answer, kept for traceability. */
    @Column(name = "raw_output", columnDefinition = "text")
    private String rawOutput;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Source source = Source.AGENT;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.PENDING_APPROVAL;

    @Column(name = "parent_version")
    private Integer parentVersion;

    @Column(name = "execution_id")
    private UUID executionId;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (id == null) id = UUID.randomUUID();
        createdAt = Instant.now();
    }
}
