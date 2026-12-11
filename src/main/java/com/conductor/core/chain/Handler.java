package com.conductor.core.chain;

/**
 * PATTERN: Chain of Responsibility.
 * Each handler does its own step (process) and then hands the work to the next handler.
 * A handler may also decide to redo earlier work first (see ReviewHandler).
 */
public abstract class Handler {
    private Handler next;

    /** Links the next handler and returns it, so links can be written in one line. */
    public Handler setNext(Handler next) { this.next = next; return next; }

    public final void handle(WorkContext ctx) {
        process(ctx);
        if (next != null) next.handle(ctx);
    }

    protected abstract void process(WorkContext ctx);
}
