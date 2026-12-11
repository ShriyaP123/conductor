package com.conductor.agent;

import com.conductor.llm.LLMClient;

public class SummarizerAgent extends AbstractAgent {
    public SummarizerAgent(LLMClient client) { super(client); }
    @Override public String name() { return "Summarizer"; }
    @Override protected String rolePrompt() { return "You are a summarizer. Combine the work into a clear final answer."; }
}
