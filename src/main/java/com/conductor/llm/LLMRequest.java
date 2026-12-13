package com.conductor.llm;

import java.util.List;

/** What we send to an AI: a role instruction plus the actual question, and optionally pictures. */
public record LLMRequest(String systemPrompt, String userPrompt, List<ImageData> images) {
    public LLMRequest(String systemPrompt, String userPrompt) { this(systemPrompt, userPrompt, List.of()); }

    public LLMRequest withImages(List<ImageData> more) { return new LLMRequest(systemPrompt, userPrompt, more); }
}
