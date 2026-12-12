package com.company.aifactory.llm;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** Observability record of one LLM call (no prompt content is stored). */
@Entity
@Table(name = "llm_calls")
@Getter
@Setter
@NoArgsConstructor
public class LlmCall {
    @Id
    private UUID id;
    @Column(name = "execution_id")
    private UUID executionId;
    @Column(nullable = false)
    private String provider;
    @Column(nullable = false)
    private String model;
    @Column(name = "agent_type", nullable = false)
    private String agentType;
    @Column(name = "prompt_name", nullable = false)
    private String promptName;
    @Column(name = "prompt_version", nullable = false)
    private String promptVersion;
    @Column(name = "duration_ms", nullable = false)
    private long durationMs;
    @Column(name = "tokens_input")
    private Integer tokensInput;
    @Column(name = "tokens_output")
    private Integer tokensOutput;
    @Column(nullable = false)
    private String status;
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
