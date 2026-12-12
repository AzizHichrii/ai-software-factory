package com.company.aifactory.llm;

import com.company.aifactory.agent.common.AgentType;

import java.util.UUID;

/** Value types exchanged with LLM providers. */
public final class LlmModels {

    private LlmModels() {}

    public record LlmRequest(AgentType agent, String promptName, String promptVersion,
                             String system, String user, UUID executionId) {}

    public record LlmResponse(String content, Integer tokensInput, Integer tokensOutput, String model) {}

    /** Result of a validated structured generation. */
    public record Structured<T>(T value, String raw, int tokensInput, int tokensOutput, String model,
                                String promptVersion, int attempts) {}
}
