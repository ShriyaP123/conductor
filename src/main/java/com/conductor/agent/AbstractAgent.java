package com.conductor.agent;

import com.conductor.llm.*;

/**
 * PATTERN: Template Method.
 * handle() is the fixed recipe (build request -> call AI -> clean up result).
 * Subclasses only fill in the small steps that differ: name, role prompt, postProcess.
 */
public abstract class AbstractAgent implements Agent {
    private final LLMClient client;

    protected AbstractAgent(LLMClient client) { this.client = client; }

    /** The role instruction, e.g. "You are a planner..." */
    protected abstract String rolePrompt();

    /** Optional hook: subclasses may clean up the AI's answer. */
    protected String postProcess(String raw) { return raw.trim(); }

    @Override
    public final String handle(String input) {            // final = recipe cannot be changed
        LLMRequest request = new LLMRequest(rolePrompt(), input);
        LLMResponse response = client.complete(request);
        return postProcess(response.text());
    }
}
