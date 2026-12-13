package com.company.aifactory.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/** Typed view of the {@code aif.*} configuration. */
@ConfigurationProperties(prefix = "aif")
public record AppProperties(Llm llm, Security security, Admin admin, Storage storage,
                            Service aiService, Runner runner, Rag rag, Workflow workflow) {

    public record Llm(String provider, int maxRetries, int timeoutSeconds, int maxInputChars) {
        public boolean isMock() {
            return provider == null || provider.equalsIgnoreCase("mock");
        }
    }

    public record Security(String jwtSecret, int accessTokenMinutes, int refreshTokenDays,
                           boolean registrationEnabled, int maxFailedLogins, int lockMinutes,
                           List<String> corsOrigins) {}

    public record Admin(String email, String password) {}

    public record Storage(String root) {}

    public record Service(String url, String token) {}

    public record Runner(String url, String token, boolean enabled, int timeoutSeconds) {}

    public record Rag(boolean enabled, String embeddings, int dimensions, int topK, int chunkSize, int chunkOverlap) {
        public boolean localHash() {
            return "hash".equalsIgnoreCase(embeddings);
        }
    }

    public record Workflow(int maxCorrectionAttempts) {}
}
