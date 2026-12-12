package com.company.aifactory.review;

import com.company.aifactory.exception.ApiException;
import com.company.aifactory.project.ProjectAccess;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class ReviewController {

    public record ReviewResponse(UUID id, UUID projectId, UUID executionId, int codeVersion, String decision,
                                 String summary, String report, int criticalCount, int majorCount, int warningCount,
                                 Instant createdAt) {
        static ReviewResponse from(ReviewReport r) {
            return new ReviewResponse(r.getId(), r.getProjectId(), r.getExecutionId(), r.getCodeVersion(),
                    r.getDecision().name(), r.getSummary(), r.getReportContent(), r.getCriticalCount(),
                    r.getMajorCount(), r.getWarningCount(), r.getCreatedAt());
        }
    }

    private final ReviewReportRepository reports;
    private final ProjectAccess access;

    public ReviewController(ReviewReportRepository reports, ProjectAccess access) {
        this.reports = reports;
        this.access = access;
    }

    @GetMapping("/projects/{projectId}/review-reports")
    public List<ReviewResponse> list(@PathVariable UUID projectId) {
        access.requireAccessible(projectId);
        return reports.findByProjectIdOrderByCreatedAtDesc(projectId).stream().map(ReviewResponse::from).toList();
    }

    @GetMapping("/review-reports/{id}")
    public ReviewResponse get(@PathVariable UUID id) {
        ReviewReport r = reports.findById(id).orElseThrow(() -> ApiException.notFound("Review report"));
        access.requireAccessible(r.getProjectId());
        return ReviewResponse.from(r);
    }
}
