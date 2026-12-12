package com.company.aifactory.agent.common;

/** Expected agent failure with a message that can be shown to the user. */
public class AgentException extends RuntimeException {
    public AgentException(String message) {
        super(message);
    }

    public AgentException(String message, Throwable cause) {
        super(message, cause);
    }
}
