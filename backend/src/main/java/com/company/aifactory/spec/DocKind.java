package com.company.aifactory.spec;

import com.company.aifactory.agent.common.AgentType;

/** The three validated deliverables, in dependency order. */
public enum DocKind {
    REQUIREMENTS(AgentType.REQUIREMENTS),
    ARCHITECTURE(AgentType.ARCHITECTURE),
    DATABASE(AgentType.DATABASE);

    private final AgentType agent;

    DocKind(AgentType agent) {
        this.agent = agent;
    }

    public AgentType agent() {
        return agent;
    }

    public static DocKind of(AgentType type) {
        for (DocKind k : values()) if (k.agent == type) return k;
        throw new IllegalArgumentException("No document for " + type);
    }
}
