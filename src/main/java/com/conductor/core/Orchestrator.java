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

    /** Routes automatically, then runs the chosen agent. Returns the answer. */
    public String run(String goal) { return run(goal, route(goal, null)); }

    public String run(String goal, Route route) {
        bus.publish(new AgentEvent("Conductor", "ROUTED", route.agentDisplayName() + " agent: " + route.reason()));
        WorkContext ctx = new WorkContext(goal);
        buildChain(route.agent()).handle(ctx);
        return ctx.answer();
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
