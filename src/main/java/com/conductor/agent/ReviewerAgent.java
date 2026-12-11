package com.conductor.agent;

import com.conductor.llm.LLMClient;

public class ReviewerAgent extends AbstractAgent {
    public ReviewerAgent(LLMClient client) { super(client); }
    @Override public String name() { return "Reviewer"; }
    @Override protected String rolePrompt() { return "You are a reviewer. Reply APPROVED or list problems."; }
}
