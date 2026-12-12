package com.company.aifactory.spec;

import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class SpecDtos {

    private SpecDtos() {}

    public record SpecResponse(UUID id, UUID projectId, String kind, int version, String status, String source,
                               String content, String structuredContent, String diagramSource, String sqlContent,
                               Integer parentVersion, UUID executionId, Instant createdAt, boolean hasRawOutput) {

        public static SpecResponse from(DocKind kind, SpecDocument d) {
            String diagram = null;
            String sql = null;
            if (d instanceof Architecture a) diagram = a.getDiagramSource();
            if (d instanceof DatabaseDesign db) {
                diagram = db.getErdSource();
                sql = db.getSqlContent();
            }
            return new SpecResponse(d.getId(), d.getProjectId(), kind.name(), d.getVersion(), d.getStatus().name(),
                    d.getSource().name(), d.getContent(), d.getStructuredContent(), diagram, sql, d.getParentVersion(),
                    d.getExecutionId(), d.getCreatedAt(), d.getRawOutput() != null);
        }
    }

    /** User edit: either a new structured JSON (re-validated) or only the Markdown text. */
    public record EditRequest(@Size(max = 200_000) String content, @Size(max = 200_000) String structuredContent,
                              @Size(max = 2000) String comment) {}

    public record DecisionRequest(@Size(max = 2000) String comment) {}

    public record GenerateRequest(@Size(max = 8000) String instructions) {}
}
