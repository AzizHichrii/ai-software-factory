package com.company.aifactory.execution;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "test_results")
@Getter
@Setter
@NoArgsConstructor
public class TestResult {

    public enum Status { PASSED, FAILED, ERROR }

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
    private Status status;
    @Column(name = "backend_compiled", nullable = false)
    private boolean backendCompiled;
    @Column(name = "frontend_built")
    private Boolean frontendBuilt;
    @Column(name = "total_tests", nullable = false)
    private int totalTests;
    @Column(name = "passed_tests", nullable = false)
    private int passedTests;
    @Column(name = "failed_tests", nullable = false)
    private int failedTests;
    @Column(name = "skipped_tests", nullable = false)
    private int skippedTests;
    @Column(name = "duration_ms", nullable = false)
    private long durationMs;
    /** JSON: test cases, coverage, runner details. */
    @Column(columnDefinition = "text")
    private String details;
    @Column(columnDefinition = "text")
    private String logs;
    @Column(name = "report_path")
    private String reportPath;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (id == null) id = UUID.randomUUID();
        createdAt = Instant.now();
    }

    public boolean isSuccessful() {
        return status == Status.PASSED;
    }
}
