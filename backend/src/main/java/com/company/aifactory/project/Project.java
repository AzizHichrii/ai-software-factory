package com.company.aifactory.project;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "projects")
@Getter
@Setter
@NoArgsConstructor
public class Project {

    public enum Status { DRAFT, IN_PROGRESS, WAITING_FOR_APPROVAL, COMPLETED, FAILED, ARCHIVED }

    public enum AppType { WEB, API, WEB_WITH_API }

    @Id
    private UUID id;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(nullable = false)
    private String name;

    @Column(columnDefinition = "text")
    private String description;

    @Column(name = "initial_prompt", nullable = false, columnDefinition = "text")
    private String initialPrompt;

    @Enumerated(EnumType.STRING)
    @Column(name = "app_type", nullable = false)
    private AppType appType = AppType.WEB_WITH_API;

    @Column(name = "target_stack", nullable = false)
    private String targetStack = "Spring Boot + Angular + PostgreSQL";

    @Column(nullable = false)
    private String language = "fr";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.DRAFT;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        if (id == null) id = UUID.randomUUID();
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
