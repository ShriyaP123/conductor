package com.conductor.llm;

/** What we send to an AI: a role instruction plus the actual question. */
public record LLMRequest(String systemPrompt, String userPrompt) {}
