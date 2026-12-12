package com.company.aifactory.export;

import com.company.aifactory.audit.AuditService;
import com.company.aifactory.project.Project;
import com.company.aifactory.project.ProjectAccess;
import com.company.aifactory.security.CurrentUser;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.util.UUID;

@RestController
@RequestMapping("/api/projects/{projectId}/export")
public class ExportController {

    private final ExportService export;
    private final ProjectAccess access;
    private final AuditService audit;

    public ExportController(ExportService export, ProjectAccess access, AuditService audit) {
        this.export = export;
        this.access = access;
        this.audit = audit;
    }

    @GetMapping
    public ResponseEntity<StreamingResponseBody> download(@PathVariable UUID projectId,
                                                          @RequestParam(required = false) Integer version) {
        Project project = access.requireAccessible(projectId);
        String name = project.getName().replaceAll("[^A-Za-z0-9-]+", "-").replaceAll("(^-|-$)", "");
        audit.record(CurrentUser.id(), "PROJECT_EXPORTED", "PROJECT", projectId, version == null ? "latest" : "v" + version);
        StreamingResponseBody body = out -> export.writeZip(project, version, out);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + (name.isEmpty() ? "project" : name) + ".zip\"")
                .contentType(MediaType.parseMediaType("application/zip"))
                .body(body);
    }
}
