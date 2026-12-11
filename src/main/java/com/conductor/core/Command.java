package com.conductor.core;

/** PATTERN: Command. A request wrapped as an object so it can be queued, logged and replayed. */
public interface Command {
    TaskResult execute();

    /** Human-readable line for the command log. */
    String description();
}
