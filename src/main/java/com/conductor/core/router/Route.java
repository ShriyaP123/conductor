package com.conductor.core.router;

/** The router's decision: which agent should handle the request, and why. */
public record Route(String agent, String reason) {
    public String agentDisplayName() {
        return agent.substring(0, 1).toUpperCase() + agent.substring(1);
    }
}
