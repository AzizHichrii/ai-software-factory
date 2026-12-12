package com.company.aifactory.project;

import com.company.aifactory.exception.ApiException;
import com.company.aifactory.security.CurrentUser;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Central ownership check: every private resource is reached through its project. */
@Component
public class ProjectAccess {

    private final ProjectRepository projects;

    public ProjectAccess(ProjectRepository projects) {
        this.projects = projects;
    }

    /** Returns the project if the current user owns it (or is admin). Unknown and foreign projects both give 404. */
    public Project requireAccessible(UUID projectId) {
        Project project = projects.findById(projectId).orElseThrow(() -> ApiException.notFound("Project"));
        if (!project.getOwnerId().equals(CurrentUser.id()) && !CurrentUser.isAdmin()) {
            throw ApiException.notFound("Project");
        }
        return project;
    }

    public Project requireWritable(UUID projectId) {
        Project project = requireAccessible(projectId);
        if (project.getStatus() == Project.Status.ARCHIVED) {
            throw ApiException.conflict("Project is archived");
        }
        return project;
    }
}
