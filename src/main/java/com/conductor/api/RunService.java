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
import com.conductor.llm.BudgetExceededException;
import com.conductor.llm.ImageData;
import com.conductor.llm.LLMClientFactory;
import com.conductor.llm.RunCancelledException;
import com.conductor.llm.RunClients;
import com.conductor.llm.RunControl;
import com.conductor.persistence.Models.RunDetail;
import com.conductor.persistence.RunRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Starts a run in the background so the HTTP request returns immediately.
 * The Orchestrator routes the request to the agent(s) it needs; a DatabaseListener (Observer)
 * saves every event, which the UI receives as a live stream (server-sent events).
 */
@Service
public class RunService {

    /**
     * Everything the user can choose for one run.
     * @param agent          "auto" (or null) to let the Conductor decide, or one agent type to force
     * @param review         for coding requests: let the Reviewer check the code and send it back if needed
     * @param agentProviders optional provider per agent, e.g. planner to openai, coder to claude (null = use provider)
     * @param maxCostUsd     stop the run when its cost reaches this (null or 0 = no limit)
     * @param maxTokens      stop the run when its tokens reach this (null or 0 = no limit)
     * @param document       text of an attached PDF (or null); documentName is its file name
     * @param images         pictures (screenshots) attached to the request, sent to the AI with each agent's request
     */
    public record Options(String goal, String provider, String agent, boolean review,
                          Map<String, String> agentProviders, Double maxCostUsd, Integer maxTokens,
                          String documentName, String document, List<ImageData> images) {
        public Options(String goal, String provider, String agent, boolean review, Map<String, String> agentProviders,
                       Double maxCostUsd, Integer maxTokens, String documentName, String document) {
            this(goal, provider, agent, review, agentProviders, maxCostUsd, maxTokens, documentName, document, List.of());
        }

        public static Options of(String goal, String provider, String agent, boolean review) {
            return new Options(goal, provider, agent, review, null, null, null, null, null);
        }
    }

    private final LLMClientFactory clients;
    private final RunRepository repo;
    private final int maxReviewRounds;
    private final String routerMode;
    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    private final Map<Long, RunControl> active = new ConcurrentHashMap<>();   // runs that are still going

    public RunService(LLMClientFactory clients, RunRepository repo,
                      @Value("${conductor.review.max-rounds:2}") int maxReviewRounds,
                      @Value("${conductor.router:keyword}") String routerMode) {
        this.clients = clients;
        this.repo = repo;
        this.maxReviewRounds = maxReviewRounds;
        this.routerMode = routerMode;
    }

    public long start(String goal, String provider, String agent, boolean review) {
        return start(Options.of(goal, provider, agent, review));
    }

    /** @throws IllegalArgumentException if a provider or agent is unknown or not available */
    public long start(Options o) {
        String name = (o.provider() == null || o.provider().isBlank())
                ? clients.defaultProvider().orElseThrow(() -> new IllegalArgumentException(LLMClientFactory.NO_PROVIDER))
                : o.provider().toLowerCase();
        if (!clients.isAvailable(name)) {
            throw new IllegalArgumentException("Provider '" + name + "' is not available (missing API key?)");
        }
        String agent = o.agent();
        if (agent != null && !agent.isBlank() && !agent.equalsIgnoreCase("auto")
                && !AgentFactory.TYPES.contains(agent.toLowerCase())) {
            throw new IllegalArgumentException("Unknown agent: " + agent);
        }
        if (o.agentProviders() != null) {
            o.agentProviders().forEach((a, p) -> {
                if (p == null || p.isBlank()) return;
                if (!AgentFactory.TYPES.contains(a.toLowerCase())) throw new IllegalArgumentException("Unknown agent: " + a);
                if (!clients.isAvailable(p.toLowerCase())) {
                    throw new IllegalArgumentException("Provider '" + p + "' for the " + a + " agent is not available");
                }
            });
        }
        if ((o.maxCostUsd() != null && o.maxCostUsd() < 0) || (o.maxTokens() != null && o.maxTokens() < 0)) {
            throw new IllegalArgumentException("Budget limits must not be negative");
        }
        ImageData.validate(o.images());
        long runId = repo.createRun(o.goal(), name);
        if (o.images() != null && !o.images().isEmpty()) repo.setImages(runId, o.images());
        if (o.document() != null && !o.document().isBlank()) repo.setDocument(runId, o.documentName(), o.document());
        RunControl control = new RunControl();
        active.put(runId, control);
        pool.submit(() -> {
            try { execute(runId, o, name, control); } finally { active.remove(runId); }
        });
        return runId;
    }

    /** Asks a running run to stop before its next AI call. @return false if it is not running */
    public boolean cancel(long runId) {
        RunControl control = active.get(runId);
        if (control == null) return false;
        control.cancel();
        return true;
    }

    public enum DeleteResult { DELETED, NOT_FOUND, STILL_RUNNING }

    /** Deletes a finished run from the history. A running one must be cancelled first. */
    public DeleteResult delete(long runId) {
        if (active.containsKey(runId)) return DeleteResult.STILL_RUNNING;
        return repo.deleteRun(runId) ? DeleteResult.DELETED : DeleteResult.NOT_FOUND;
    }

    public Optional<RunDetail> get(long runId) { return repo.getRun(runId); }

    private void execute(long runId, Options o, String provider, RunControl control) {
        DatabaseListener listener = new DatabaseListener(runId, repo);
        EventBus bus = new EventBus();                       // one bus per run
        bus.subscribe(listener);
        RunClients run = null;
        try {
            run = clients.createRun(provider, o.agentProviders() == null ? Map.of() : lower(o.agentProviders()),
                    o.maxCostUsd() == null ? 0 : o.maxCostUsd(), o.maxTokens() == null ? 0 : o.maxTokens(), control,
                    msg -> bus.publish(new AgentEvent("System", "RETRY", msg)), o.images() == null ? List.of() : o.images());       // Decorator reports retries
            RunClients rc = run;
            TaskRouter router = "llm".equalsIgnoreCase(routerMode)
                    ? new LLMRouter(rc.client("conductor"), new KeywordRouter())
                    : new KeywordRouter();
            Orchestrator conductor = new Orchestrator(new AgentFactory(rc::client), bus, router, maxReviewRounds, o.review());
            List<Route> routes = conductor.plan(o.goal(), o.agent());   // which agent(s) does this request need?
            Map<String, String> overrides = o.agentProviders() == null ? Map.of() : lower(o.agentProviders());
            List<String> assigned = new java.util.ArrayList<>();
            for (Route r : routes) assigned.add(r.agent());
            if (o.review() && assigned.contains("coder")) assigned.add("reviewer");
            // Tell the UI which provider and model each agent will use ("summarizer:openai+coder:claude" is kept with the run)
            for (String a : assigned.stream().distinct().toList()) {
                String p = clients.providerFor(a, provider, overrides);
                bus.publish(new AgentEvent(a.substring(0, 1).toUpperCase() + a.substring(1), "ASSIGNED", p + "|" + clients.modelOf(p)));
            }
            repo.setAgent(runId, routes.stream().map(r -> r.agent() + ":" + clients.providerFor(r.agent(), provider, overrides))
                    .collect(Collectors.joining("+")));
            String answer = conductor.run(o.goal(), routes, o.documentName(), o.document());
            repo.finishRun(runId, "COMPLETED", answer, rc.total(), rc.perAgent());
        } catch (RunCancelledException e) {
            repo.addEvent(runId, "System", "CANCELLED", e.getMessage());
            finish(runId, "CANCELLED", run);
        } catch (BudgetExceededException e) {
            repo.addEvent(runId, "System", "STOPPED", e.getMessage());
            finish(runId, "STOPPED", run);
        } catch (Exception e) {
            repo.addEvent(runId, "System", "FAILED", String.valueOf(e.getMessage()));
            finish(runId, "FAILED", run);
        }
    }

    private void finish(long runId, String status, RunClients run) {
        repo.finishRun(runId, status, null, run == null ? null : run.total(), run == null ? null : run.perAgent());
    }

    private static Map<String, String> lower(Map<String, String> in) {
        return in.entrySet().stream().collect(Collectors.toMap(e -> e.getKey().toLowerCase(), Map.Entry::getValue));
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
