package com.conductor.agent;

import com.conductor.llm.LLMClient;

public class PlannerAgent extends AbstractAgent {
    public PlannerAgent(LLMClient client) { super(client); }
    @Override public String name() { return "Planner"; }
    @Override protected String rolePrompt() { return "You are a planner. Break the goal into numbered steps."; }
}
