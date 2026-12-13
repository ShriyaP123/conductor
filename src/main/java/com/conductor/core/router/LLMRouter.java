package com.conductor.core.router;

import com.conductor.agent.AgentFactory;
import com.conductor.llm.LLMClient;
import com.conductor.llm.LLMRequest;
import com.conductor.llm.LLMResponse;

/**
 * Asks the AI itself which agent fits the request (one short call).
 * If the reply does not name a known agent, or the call fails, the fallback router decides,
 * so routing never breaks a run.
 */
public class LLMRouter implements TaskRouter {
    static final String PROMPT = "You are a router. Reply with exactly one word, the best agent for the user's request, "
            + "chosen from: " + String.join(", ", AgentFactory.TYPES) + ". "
            + "planner = make a plan or steps; researcher = explain or research a topic; coder = write or fix code; "
            + "reviewer = check or critique given work; summarizer = shorten given text; translator = translate text.";

    private final LLMClient client;
    private final TaskRouter fallback;

    public LLMRouter(LLMClient client, TaskRouter fallback) {
        this.client = client;
        this.fallback = fallback;
    }

    /** Several steps are detected by the free keyword router; a single step is classified by the AI. */
    @Override
    public java.util.List<Route> routeAll(String request) {
        java.util.List<Route> multi = fallback.routeAll(request);
        return multi.size() > 1 ? multi : java.util.List.of(route(request));
    }

    @Override
    public Route route(String request) {
        try {
            LLMResponse r = client.complete(new LLMRequest(PROMPT, request));
            String answer = r.text().toLowerCase();
            for (String type : AgentFactory.TYPES) {
                if (answer.contains(type)) return new Route(type, "The AI router chose " + type);
            }
        } catch (RuntimeException e) {
            // fall through to the keyword router
        }
        return fallback.route(request);
    }
}
