package com.company.aifactory.agent.common;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Normalised agent result (section 4.9). {@code data} carries step-specific signals for the orchestrator. */
public class AgentOutcome {

    private final String summary;
    private final List<String> warnings = new ArrayList<>();
    private final Map<String, Object> data = new HashMap<>();
    private boolean needsInput;
    private int tokensInput;
    private int tokensOutput;
    private String model;
    private String promptVersion;

    public AgentOutcome(String summary) {
        this.summary = summary;
    }

    public AgentOutcome warn(String warning) {
        warnings.add(warning);
        return this;
    }

    public AgentOutcome put(String key, Object value) {
        data.put(key, value);
        return this;
    }

    public AgentOutcome llm(int in, int out, String model, String promptVersion) {
        this.tokensInput += in;
        this.tokensOutput += out;
        this.model = model;
        this.promptVersion = promptVersion;
        return this;
    }

    public AgentOutcome needsInput(boolean value) {
        this.needsInput = value;
        return this;
    }

    public String summary() { return summary; }
    public List<String> warnings() { return warnings; }
    public Map<String, Object> data() { return data; }
    public boolean needsInput() { return needsInput; }
    public int tokensInput() { return tokensInput; }
    public int tokensOutput() { return tokensOutput; }
    public String model() { return model; }
    public String promptVersion() { return promptVersion; }

    public boolean flag(String key) {
        return Boolean.TRUE.equals(data.get(key));
    }
}
