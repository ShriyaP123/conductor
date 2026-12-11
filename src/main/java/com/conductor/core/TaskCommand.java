package com.conductor.core;

import com.conductor.agent.Agent;
import com.conductor.event.AgentEvent;
import com.conductor.event.EventBus;

/**
 * PATTERN: Command (concrete command).
 * "Run this agent on this input" as an object. It also publishes the START/DONE events,
 * so every executed task shows up in the live feed.
 */
public class TaskCommand implements Command {
    private final Agent agent;
    private final String input;
    private final EventBus bus;

    public TaskCommand(Agent agent, String input, EventBus bus) {
        this.agent = agent;
        this.input = input;
        this.bus = bus;
    }

    @Override
    public TaskResult execute() {
        bus.publish(new AgentEvent(agent.name(), "START", "working..."));
        String output = agent.handle(input);
        bus.publish(new AgentEvent(agent.name(), "DONE", output));
        return new TaskResult(agent.name(), output);
    }

    @Override
    public String description() { return agent.name() + " (input " + input.length() + " chars)"; }
}
