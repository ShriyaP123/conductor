package com.conductor.agent;

import com.conductor.llm.LLMClient;

/** Extension demo: a brand new agent in a few lines. Only AgentFactory and the chain needed a new line. */
public class TranslatorAgent extends AbstractAgent {
    public TranslatorAgent(LLMClient client) { super(client); }
    @Override public String name() { return "Translator"; }
    @Override protected String rolePrompt() { return "You are a translator. Translate the final answer into Spanish."; }
}
