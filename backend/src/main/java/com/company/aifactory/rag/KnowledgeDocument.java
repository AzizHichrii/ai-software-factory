package com.company.aifactory.rag;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "knowledge_documents")
@Getter
@Setter
@NoArgsConstructor
public class KnowledgeDocument {

    public enum Status { UPLOADED, PROCESSING, INDEXED, FAILED }

    @Id
    private UUID id;
    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;
    @Column(nullable = false)
    private String name;
    @Column(name = "source_path", nullable = false)
    private String sourcePath;
    @Column(name = "document_type", nullable = false)
    private String documentType;
    @Column(nullable = false)
    private boolean shared;
    @Column(name = "doc_version", nullable = false)
    private int docVersion = 1;
    @Enumerated(EnumType.STRING)
    @Column(name = "processing_status", nullable = false)
    private Status processingStatus = Status.UPLOADED;
    @Column(name = "chunk_count", nullable = false)
    private int chunkCount;
    @Column(name = "error_message", columnDefinition = "text")
    private String errorMessage;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (id == null) id = UUID.randomUUID();
        createdAt = Instant.now();
    }
}
