package com.conductor.core.chain;

import com.conductor.agent.Agent;
import com.conductor.agent.AgentFactory;
import com.conductor.core.TaskCommand;
import com.conductor.core.TaskQueue;
import com.conductor.core.TaskResult;
import com.conductor.event.EventBus;

/** A link in the chain that runs one agent, via a TaskCommand on the queue. */
public class AgentHandler extends Handler {
    private final String agentType;
    private final AgentFactory factory;
    private final TaskQueue queue;
    private final EventBus bus;
    private final boolean producesAnswer;

    /** @param producesAnswer false for a checker (the reviewer), whose output is not the user's answer */
    public AgentHandler(String agentType, AgentFactory factory, TaskQueue queue, EventBus bus, boolean producesAnswer) {
        this.agentType = agentType;
        this.factory = factory;
        this.queue = queue;
        this.bus = bus;
        this.producesAnswer = producesAnswer;
    }

    public AgentHandler(String agentType, AgentFactory factory, TaskQueue queue, EventBus bus) {
        this(agentType, factory, queue, bus, true);
    }

    @Override
    public void process(WorkContext ctx) {                 // public so ReviewHandler can call it again
        Agent agent = factory.create(agentType);           // Factory
        queue.enqueue(new TaskCommand(agent, ctx.work(), bus));   // Command
        TaskResult result = queue.runNext();
        ctx.addOutput(result.output(), producesAnswer);
    }
}
