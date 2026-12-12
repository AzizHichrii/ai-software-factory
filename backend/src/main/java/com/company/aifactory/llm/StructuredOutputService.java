package com.company.aifactory.llm;

import com.company.aifactory.agent.common.AgentType;
import com.company.aifactory.llm.LlmModels.*;
import com.company.aifactory.llm.PromptRegistry.PromptTemplate;
import com.company.aifactory.shared.Json;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * Call -> extract JSON -> parse -> validate -> one bounded repair attempt (section 7.3).
 * An LLM answer is never trusted without passing the schema validator.
 */
@Service
public class StructuredOutputService {

    private static final int MAX_ATTEMPTS = 2;

    private final LlmService llm;
    private final PromptRegistry prompts;

    public StructuredOutputService(LlmService llm, PromptRegistry prompts) {
        this.llm = llm;
        this.prompts = prompts;
    }

    public <T> Structured<T> generate(AgentType agent, String promptName, Map<String, String> vars, Class<T> type,
                                      Function<T, List<String>> validator, UUID executionId) {
        PromptTemplate template = prompts.get(promptName);
        String system = template.renderSystem(vars);
        String user = template.renderUser(vars);
        int tokensIn = 0;
        int tokensOut = 0;
        String model = llm.model();
        String lastRaw = null;
        List<String> lastErrors = List.of();
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            String prompt = attempt == 1 ? user : repairPrompt(user, lastRaw, lastErrors);
            LlmResponse response = llm.call(new LlmRequest(agent, promptName, template.version(), system, prompt, executionId));
            tokensIn += response.tokensInput() == null ? 0 : response.tokensInput();
            tokensOut += response.tokensOutput() == null ? 0 : response.tokensOutput();
            if (response.model() != null) model = response.model();
            lastRaw = response.content();
            try {
                T value = Json.read(extractJson(lastRaw), type);
                lastErrors = validator.apply(value);
                if (lastErrors.isEmpty()) {
                    return new Structured<>(value, lastRaw, tokensIn, tokensOut, model, template.version(), attempt);
                }
            } catch (IllegalArgumentException e) {
                lastErrors = List.of(e.getMessage());
            }
        }
        throw new LlmException("LLM output did not match the expected schema: " + String.join("; ", lastErrors), false);
    }

    /** Strips Markdown fences / prose around the first JSON object. */
    public static String extractJson(String raw) {
        if (raw == null) throw new IllegalArgumentException("empty response");
        String text = raw.trim();
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end <= start) throw new IllegalArgumentException("no JSON object found in the response");
        return text.substring(start, end + 1);
    }

    private static String repairPrompt(String original, String raw, List<String> errors) {
        String shown = raw == null ? "" : raw.length() > 6000 ? raw.substring(0, 6000) : raw;
        return original + "\n\n### CORRECTION REQUIRED\nYour previous answer was rejected by the schema validator.\n"
                + "Errors:\n- " + String.join("\n- ", errors)
                + "\n\nPrevious answer:\n" + shown
                + "\n\nReturn ONLY the corrected JSON object, with no Markdown fences and no comments.";
    }
}
