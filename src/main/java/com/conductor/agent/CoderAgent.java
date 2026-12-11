package com.conductor.agent;

import com.conductor.llm.LLMClient;

public class CoderAgent extends AbstractAgent {
    public CoderAgent(LLMClient client) { super(client); }
    @Override public String name() { return "Coder"; }
    @Override protected String rolePrompt() { return "You are a coder. Write a short, correct code example."; }
}
