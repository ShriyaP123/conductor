package com.conductor.llm;

/** A flag the user can set to stop a run. The BudgetLimitClient checks it before every AI call. */
public class RunControl {
    private volatile boolean cancelled;

    public void cancel() { cancelled = true; }
    public boolean isCancelled() { return cancelled; }
}
