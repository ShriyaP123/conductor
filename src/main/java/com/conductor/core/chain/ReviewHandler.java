package com.conductor.core.chain;

import com.conductor.event.AgentEvent;
import com.conductor.event.EventBus;

/**
 * PATTERN: Chain of Responsibility (a handler that can reject).
 * Runs the reviewer. If the draft is not approved, it sends the work back to the coder
 * (up to maxRounds times) before letting the chain continue.
 */
public class ReviewHandler extends Handler {
    private final AgentHandler reviewer;
    private final AgentHandler coder;
    private final int maxRounds;
    private final EventBus bus;

    public ReviewHandler(AgentHandler reviewer, AgentHandler coder, int maxRounds, EventBus bus) {
        this.reviewer = reviewer;
        this.coder = coder;
        this.maxRounds = maxRounds;
        this.bus = bus;
    }

    @Override
    protected void process(WorkContext ctx) {
        int rework = 0;
        while (true) {
            reviewer.process(ctx);
            if (isApproved(ctx.lastOutput())) return;
            if (rework >= maxRounds) {
                bus.publish(new AgentEvent("Reviewer", "REJECTED",
                        "Review limit of " + maxRounds + " rounds reached; continuing with the latest draft"));
                return;
            }
            rework++;
            bus.publish(new AgentEvent("Reviewer", "REJECTED", "Round " + rework + ": " + ctx.lastOutput()));
            ctx.addNote("Please revise the code to address the reviewer's feedback above.");
            coder.process(ctx);                            // send the work back
        }
    }

    static boolean isApproved(String reviewText) {
        return reviewText.trim().toUpperCase().startsWith("APPROVED");
    }
}
