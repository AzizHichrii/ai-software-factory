package com.company.aifactory.artifact;

import com.company.aifactory.exception.ApiException;
import com.company.aifactory.project.ProjectAccess;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class ArtifactController {

    private static final long MAX_INLINE_BYTES = 512 * 1024;

    public record ArtifactResponse(UUID id, String name, String path, String type, int version, String contentType,
                                   String checksum, long sizeBytes, String producer, String validationStatus,
                                   UUID executionId, Instant createdAt) {
        static ArtifactResponse from(Artifact a) {
            return new ArtifactResponse(a.getId(), a.getName(), a.getRelativePath(), a.getArtifactType().name(),
                    a.getVersion(), a.getContentType(), a.getChecksum(), a.getSizeBytes(), a.getProducer(),
                    a.getValidationStatus(), a.getExecutionId(), a.getCreatedAt());
        }
    }

    private final ArtifactService service;
    private final ArtifactRepository repository;
    private final ProjectAccess access;

    public ArtifactController(ArtifactService service, ArtifactRepository repository, ProjectAccess access) {
        this.service = service;
        this.repository = repository;
        this.access = access;
    }

    /** Files of a code version (latest when version is omitted). */
    @GetMapping("/projects/{projectId}/artifacts")
    public Map<String, Object> list(@PathVariable UUID projectId, @RequestParam(required = false) Integer version) {
        access.requireAccessible(projectId);
        int latest = service.latestVersion(projectId);
        int v = version == null ? latest : version;
        List<ArtifactResponse> files = service.list(projectId, v).stream().map(ArtifactResponse::from).toList();
        return Map.of("version", v, "latestVersion", latest, "files", files);
    }

    @GetMapping("/artifacts/{id}")
    public ArtifactResponse get(@PathVariable UUID id) {
        return ArtifactResponse.from(load(id));
    }

    @GetMapping("/artifacts/{id}/content")
    public Map<String, Object> content(@PathVariable UUID id) {
        Artifact a = load(id);
        if (a.getSizeBytes() > MAX_INLINE_BYTES) throw ApiException.badRequest("File too large to display");
        return Map.of("path", a.getRelativePath(), "contentType", a.getContentType(), "content", service.readContent(a));
    }

    private Artifact load(UUID id) {
        Artifact a = repository.findById(id).orElseThrow(() -> ApiException.notFound("Artifact"));
        access.requireAccessible(a.getProjectId());
        return a;
    }
}
