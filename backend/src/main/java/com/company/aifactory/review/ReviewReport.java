package com.company.aifactory.review;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "review_reports")
@Getter
@Setter
@NoArgsConstructor
public class ReviewReport {

    public enum Decision { APPROVED, APPROVED_WITH_WARNINGS, NEEDS_REVISION, REJECTED }

    @Id
    private UUID id;
    @Column(name = "project_id", nullable = false)
    private UUID projectId;
    @Column(name = "execution_id")
    private UUID executionId;
    @Column(name = "code_version", nullable = false)
    private int codeVersion;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Decision decision;
    @Column(columnDefinition = "text")
    private String summary;
    /** JSON of the full structured report (findings, conforming points, suggestions). */
    @Column(name = "report_content", nullable = false, columnDefinition = "text")
    private String reportContent;
    @Column(name = "critical_count", nullable = false)
    private int criticalCount;
    @Column(name = "major_count", nullable = false)
    private int majorCount;
    @Column(name = "warning_count", nullable = false)
    private int warningCount;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (id == null) id = UUID.randomUUID();
        createdAt = Instant.now();
    }
}
