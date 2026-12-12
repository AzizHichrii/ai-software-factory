package com.company.aifactory.agent.common;

/** A specialised agent: one objective, defined inputs, structured output, traceable execution. */
public interface Agent {

    AgentType type();

    AgentOutcome run(AgentContext context);
}
