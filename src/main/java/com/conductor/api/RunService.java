package com.conductor.api;

import com.conductor.agent.AgentFactory;
import com.conductor.core.Orchestrator;
import com.conductor.core.router.KeywordRouter;
import com.conductor.core.router.LLMRouter;
import com.conductor.core.router.Route;
import com.conductor.core.router.TaskRouter;
import com.conductor.event.AgentEvent;
import com.conductor.event.EventBus;
import com.conductor.event.EventListener;
import com.conductor.llm.ClientStack;
import com.conductor.llm.LLMClientFactory;
import com.conductor.persistence.RunRepository;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Starts a run in the background so the HTTP request returns immediately.
 * The Orchestrator routes the request to the right agent; a DatabaseListener (Observer)
 * saves every event, which is what the UI polls for the live feed.
 */
@Service
public class RunService {
    private final LLMClientFactory clients;
    private final RunRepository repo;
    private final int maxReviewRounds;
    private final String routerMode;
    private final ExecutorService pool = Executors.newFixedThreadPool(4);

    public RunService(LLMClientFactory clients, RunRepository repo,
                      @Value("${conductor.review.max-rounds:2}") int maxReviewRounds,
                      @Value("${conductor.router:keyword}") String routerMode) {
        this.clients = clients;
        this.repo = repo;
        this.maxReviewRounds = maxReviewRounds;
        this.routerMode = routerMode;
    }

    /**
     * @param agent  "auto" (or null) to let the Conductor decide, or one agent type to force
     * @param review for coding requests: let the Reviewer check the code and send it back if needed
     * @throws IllegalArgumentException if the provider or agent is unknown or not available
     */
    public long start(String goal, String provider, String agent, boolean review) {
        String name = (provider == null || provider.isBlank()) ? "mock" : provider.toLowerCase();
        if (!clients.isAvailable(name)) {
            throw new IllegalArgumentException("Provider '" + name + "' is not available (missing API key?)");
        }
        if (agent != null && !agent.isBlank() && !agent.equalsIgnoreCase("auto")
                && !AgentFactory.TYPES.contains(agent.toLowerCase())) {
            throw new IllegalArgumentException("Unknown agent: " + agent);
        }
        long runId = repo.createRun(goal, name);
        pool.submit(() -> execute(runId, goal, name, agent, review));
        return runId;
    }

    private void execute(long runId, String goal, String provider, String agent, boolean review) {
        DatabaseListener listener = new DatabaseListener(runId, repo);
        EventBus bus = new EventBus();                       // one bus per run
        bus.subscribe(listener);
        ClientStack stack = null;
        try {
            stack = clients.create(provider,
                    msg -> bus.publish(new AgentEvent("System", "RETRY", msg)));   // Decorator reports retries
            TaskRouter router = "llm".equalsIgnoreCase(routerMode)
                    ? new LLMRouter(stack.client(), new KeywordRouter())
                    : new KeywordRouter();
            Orchestrator conductor = new Orchestrator(new AgentFactory(stack.client()), bus, router, maxReviewRounds, review);
            Route route = conductor.route(goal, agent);      // which agent should handle this request?
            repo.setAgent(runId, route.agent());
            String answer = conductor.run(goal, route);
            repo.finishRun(runId, "COMPLETED", answer, stack.usage().get());
        } catch (Exception e) {
            repo.addEvent(runId, "System", "FAILED", String.valueOf(e.getMessage()));
            repo.finishRun(runId, "FAILED", null, stack == null ? null : stack.usage().get());
        }
    }

    /** PATTERN: Observer. Saves each event to the repository. */
    private static class DatabaseListener implements EventListener {
        private final long runId;
        private final RunRepository repo;

        DatabaseListener(long runId, RunRepository repo) { this.runId = runId; this.repo = repo; }

        @Override
        public void onEvent(AgentEvent e) {
            repo.addEvent(runId, e.agentName(), e.status(), e.detail());
        }
    }
}
