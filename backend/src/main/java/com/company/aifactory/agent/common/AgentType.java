package com.company.aifactory.agent.common;

/** The specialised agents, in workflow order. CORRECTION loops back to TESTING. */
public enum AgentType {
    REQUIREMENTS(true),
    ARCHITECTURE(true),
    DATABASE(true),
    CODE_GENERATION(false),
    TESTING(false),
    REVIEW(false),
    CORRECTION(false);

    private final boolean requiresApproval;

    AgentType(boolean requiresApproval) {
        this.requiresApproval = requiresApproval;
    }

    /** Steps whose output must be validated by a human before the next step starts. */
    public boolean requiresApproval() {
        return requiresApproval;
    }
}
