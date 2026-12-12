package com.company.aifactory.artifact;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** One file produced by an agent, tied to a project, a code version and an execution. */
@Entity
@Table(name = "artifacts")
@Getter
@Setter
@NoArgsConstructor
public class Artifact {

    public enum Type { SOURCE, TEST, CONFIG, DOCUMENT, SQL, DIAGRAM, MANIFEST, REPORT }

    @Id
    private UUID id;
    @Column(name = "project_id", nullable = false)
    private UUID projectId;
    @Column(name = "execution_id")
    private UUID executionId;
    @Enumerated(EnumType.STRING)
    @Column(name = "artifact_type", nullable = false)
    private Type artifactType;
    @Column(nullable = false)
    private String name;
    @Column(name = "relative_path", nullable = false)
    private String relativePath;
    @Column(nullable = false)
    private int version;
    @Column(name = "storage_path", nullable = false)
    private String storagePath;
    @Column(name = "content_type", nullable = false)
    private String contentType;
    @Column(nullable = false)
    private String checksum;
    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;
    @Column(nullable = false)
    private String producer;
    @Column(name = "validation_status", nullable = false)
    private String validationStatus = "VALID";
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (id == null) id = UUID.randomUUID();
        createdAt = Instant.now();
    }
}
