package com.company.aifactory.execution;

import com.company.aifactory.exception.ApiException;
import com.company.aifactory.project.ProjectAccess;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class TestResultController {

    public record TestResultResponse(UUID id, UUID projectId, UUID executionId, int codeVersion, String status,
                                     boolean backendCompiled, Boolean frontendBuilt, int totalTests, int passedTests,
                                     int failedTests, int skippedTests, long durationMs, String details, String logs,
                                     Instant createdAt) {
        static TestResultResponse from(TestResult t, boolean withLogs) {
            return new TestResultResponse(t.getId(), t.getProjectId(), t.getExecutionId(), t.getCodeVersion(),
                    t.getStatus().name(), t.isBackendCompiled(), t.getFrontendBuilt(), t.getTotalTests(),
                    t.getPassedTests(), t.getFailedTests(), t.getSkippedTests(), t.getDurationMs(), t.getDetails(),
                    withLogs ? t.getLogs() : null, t.getCreatedAt());
        }
    }

    private final TestResultRepository results;
    private final ProjectAccess access;

    public TestResultController(TestResultRepository results, ProjectAccess access) {
        this.results = results;
        this.access = access;
    }

    @GetMapping("/projects/{projectId}/test-results")
    public List<TestResultResponse> list(@PathVariable UUID projectId) {
        access.requireAccessible(projectId);
        return results.findByProjectIdOrderByCreatedAtDesc(projectId).stream()
                .map(t -> TestResultResponse.from(t, false)).toList();
    }

    @GetMapping("/test-results/{id}")
    public TestResultResponse get(@PathVariable UUID id) {
        TestResult t = results.findById(id).orElseThrow(() -> ApiException.notFound("Test result"));
        access.requireAccessible(t.getProjectId());
        return TestResultResponse.from(t, true);
    }
}
