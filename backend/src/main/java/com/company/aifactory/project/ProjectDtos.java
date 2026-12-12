package com.company.aifactory.project;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class ProjectDtos {

    private ProjectDtos() {}

    public static final int MAX_PROMPT = 8000;

    public record CreateProjectRequest(
            @NotBlank @Size(max = 120) String name,
            @Size(max = 2000) String description,
            @NotBlank @Size(min = 30, max = MAX_PROMPT, message = "must be between 30 and 8000 characters") String initialPrompt,
            @NotNull Project.AppType appType,
            @Size(max = 120) String targetStack,
            @Pattern(regexp = "fr|en") String language) {}

    public record UpdateProjectRequest(
            @NotBlank @Size(max = 120) String name,
            @Size(max = 2000) String description,
            @NotBlank @Size(min = 30, max = MAX_PROMPT, message = "must be between 30 and 8000 characters") String initialPrompt,
            @NotNull Project.AppType appType,
            @Pattern(regexp = "fr|en") String language) {}

    public record ProjectResponse(UUID id, String name, String description, String initialPrompt,
                                  String appType, String targetStack, String language, String status,
                                  Instant createdAt, Instant updatedAt, UUID activeWorkflowId,
                                  String currentStep, String workflowStatus) {

        public static ProjectResponse from(Project p, UUID workflowId, String step, String workflowStatus) {
            return new ProjectResponse(p.getId(), p.getName(), p.getDescription(), p.getInitialPrompt(),
                    p.getAppType().name(), p.getTargetStack(), p.getLanguage(), p.getStatus().name(),
                    p.getCreatedAt(), p.getUpdatedAt(), workflowId, step, workflowStatus);
        }
    }

    public record DashboardResponse(long totalProjects, long inProgress, long waitingForApproval,
                                    long completed, long failed, java.util.List<ProjectResponse> recentProjects,
                                    java.util.List<java.util.Map<String, Object>> recentActivity) {}
}
