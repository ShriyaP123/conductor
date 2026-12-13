package com.conductor.agent;

import com.conductor.llm.LLMClient;

/**
 * PATTERN: Factory.
 * Callers ask for an agent by name ("coder") instead of using "new" everywhere.
 * Adding a new agent type means editing only this one place.
 */
public class AgentFactory {
    /** Every agent type this factory can build. */
    public static final java.util.List<String> TYPES =
            java.util.List.of("planner", "researcher", "coder", "reviewer", "summarizer", "translator");

    private final java.util.function.Function<String, LLMClient> clients;

    /** One AI client for every agent. */
    public AgentFactory(LLMClient client) { this.clients = type -> client; }

    /** A separate AI client per agent type, so each agent can use its own provider. */
    public AgentFactory(java.util.function.Function<String, LLMClient> clientPerAgent) { this.clients = clientPerAgent; }

    public Agent create(String type) {
        LLMClient client = clients.apply(type.toLowerCase());
        return switch (type.toLowerCase()) {
            case "planner"    -> new PlannerAgent(client);
            case "researcher" -> new ResearcherAgent(client);
            case "coder"      -> new CoderAgent(client);
            case "reviewer"   -> new ReviewerAgent(client);
            case "summarizer" -> new SummarizerAgent(client);
            case "translator" -> new TranslatorAgent(client);
            default -> throw new IllegalArgumentException("Unknown agent: " + type);
        };
    }
}
