package com.conductor.agent;

import com.conductor.llm.LLMClient;

public class ResearcherAgent extends AbstractAgent {
    public ResearcherAgent(LLMClient client) { super(client); }
    @Override public String name() { return "Researcher"; }
    @Override protected String rolePrompt() { return "You are a researcher. Explain the key facts about the topic."; }
}
