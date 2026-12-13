package com.conductor.agent;

import com.conductor.llm.LLMClient;

public class ReviewerAgent extends AbstractAgent {
    public ReviewerAgent(LLMClient client) { super(client); }
    @Override public String name() { return "Reviewer"; }
    @Override protected String rolePrompt() { return "You are a reviewer. If the work is correct, reply with the single word APPROVED. Otherwise list the problems briefly and do NOT start your reply with the word APPROVED."; }
}
