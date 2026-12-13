package com.conductor.core.router;

/**
 * The router's decision: which agent should handle the request, and why.
 * @param task the part of the request this agent is responsible for (only set when a request has several steps)
 */
public record Route(String agent, String reason, String task) {
    public Route(String agent, String reason) { this(agent, reason, null); }

    public String agentDisplayName() {
        return agent.substring(0, 1).toUpperCase() + agent.substring(1);
    }
}
