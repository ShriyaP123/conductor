package com.conductor.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * PATTERN: Command (invoker).
 * Commands are queued, executed one at a time, and recorded in a log.
 * Because every command is an object, the whole log can be replayed.
 */
public class TaskQueue {
    private final Deque<Command> pending = new ArrayDeque<>();
    private final List<Command> executed = new ArrayList<>();

    public void enqueue(Command c) { pending.addLast(c); }

    public TaskResult runNext() {
        Command c = pending.pollFirst();
        if (c == null) throw new IllegalStateException("No queued command");
        TaskResult result = c.execute();
        executed.add(c);                       // the command log
        return result;
    }

    /** Executes every command that has been run so far, again, in the same order. */
    public List<TaskResult> replay() {
        List<TaskResult> results = new ArrayList<>();
        for (Command c : new ArrayList<>(executed)) results.add(c.execute());
        return results;
    }

    public List<String> log() { return executed.stream().map(Command::description).toList(); }

    public int pendingCount() { return pending.size(); }
}
