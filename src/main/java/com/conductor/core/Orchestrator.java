package com.conductor.core;

import com.conductor.agent.AgentFactory;
import com.conductor.core.chain.AgentHandler;
import com.conductor.core.chain.Handler;
import com.conductor.core.chain.ReviewHandler;
import com.conductor.core.chain.WorkContext;
import com.conductor.core.router.KeywordRouter;
import com.conductor.core.router.Route;
import com.conductor.core.router.TaskRouter;
import com.conductor.event.AgentEvent;
import com.conductor.event.EventBus;

/**
 * PATTERN: Mediator.
 * The "conductor". It reads the user's request, asks a TaskRouter (Strategy) which ONE agent
 * should handle it, and runs only that agent. Research goes to the Researcher, code to the Coder,
 * and so on. Agents never talk to each other; they only talk to this class.
 *
 * For coding requests the user may ask for a review: then a Chain of Responsibility
 * (coder -> review) lets the Reviewer send the code back to the Coder.
 */
public class Orchestrator {
    private final AgentFactory factory;
    private final EventBus bus;
    private final TaskRouter router;
    private final int maxReviewRounds;
    private final boolean review;
    private final TaskQueue queue = new TaskQueue();

    public Orchestrator(AgentFactory factory, EventBus bus) {
        this(factory, bus, new KeywordRouter(), 2, false);
    }

    public Orchestrator(AgentFactory factory, EventBus bus, TaskRouter router, int maxReviewRounds, boolean review) {
        this.factory = factory;
        this.bus = bus;
        this.router = router;
        this.maxReviewRounds = maxReviewRounds;
        this.review = review;
    }

    /**
     * Decides which agent handles the request.
     * @param forcedAgent an agent type chosen by the user, or null / "auto" to let the router decide
     */
    public Route route(String goal, String forcedAgent) {
        if (forcedAgent != null && !forcedAgent.isBlank() && !forcedAgent.equalsIgnoreCase("auto")) {
            String type = forcedAgent.toLowerCase();
            if (!AgentFactory.TYPES.contains(type)) throw new IllegalArgumentException("Unknown agent: " + forcedAgent);
            return new Route(type, "Agent chosen by the user");
        }
        return router.route(goal);
    }

    /**
     * The agents this request needs, in order (usually just one). A forced agent always gives one.
     * Several are returned only when the request clearly asks for several steps, e.g. "research X, then write the code".
     */
    public java.util.List<Route> plan(String goal, String forcedAgent) {
        if (forcedAgent != null && !forcedAgent.isBlank() && !forcedAgent.equalsIgnoreCase("auto")) {
            return java.util.List.of(route(goal, forcedAgent));
        }
        return router.routeAll(goal);
    }

    /** Routes automatically, then runs the chosen agent. Returns the answer. */
    public String run(String goal) { return run(goal, plan(goal, null)); }

    public String run(String goal, Route route) { return run(goal, java.util.List.of(route)); }

    /** Runs only the agents in the plan, one after another; each sees the work done so far. */
    public String run(String goal, java.util.List<Route> routes) { return run(goal, routes, null, null); }

    /** Same, with an attached document (its text is given to every agent that runs). */
    public String run(String goal, java.util.List<Route> routes, String documentName, String document) {
        String names = routes.stream().map(Route::agentDisplayName).collect(java.util.stream.Collectors.joining(", then "));
        String why = routes.size() == 1 ? routes.get(0).reason() : "the request has " + routes.size() + " steps";
        bus.publish(new AgentEvent("Conductor", "ROUTED", names + " agent" + (routes.size() > 1 ? "s" : "") + ": " + why));
        WorkContext ctx = new WorkContext(goal, documentName, document);
        java.util.List<String> parts = new java.util.ArrayList<>();
        for (Route r : routes) {
            if (routes.size() > 1 && r.task() != null) {
                ctx.addNote("[Your step now: " + r.task() + "]\nDo only this step. Use the work above if it helps.");
            }
            buildChain(r.agent()).handle(ctx);
            parts.add(ctx.answer());
        }
        if (routes.size() == 1) return parts.get(0);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < routes.size(); i++) {
            if (i > 0) out.append("\n\n");
            out.append("## ").append(routes.get(i).agentDisplayName()).append("\n").append(parts.get(i));
        }
        return out.toString();
    }

    /** The command log and replay of the most recent run. */
    public TaskQueue queue() { return queue; }

    private Handler buildChain(String agentType) {
        AgentHandler main = new AgentHandler(agentType, factory, queue, bus);
        if (review && agentType.equals("coder")) {
            AgentHandler reviewer = new AgentHandler("reviewer", factory, queue, bus, false);
            main.setNext(new ReviewHandler(reviewer, main, maxReviewRounds, bus));
        }
        return main;
    }
}
