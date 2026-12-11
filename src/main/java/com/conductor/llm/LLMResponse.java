package com.conductor.llm;

/**
 * What the AI sends back: the text plus token counts (used for the cost report).
 * cached = true means the answer came from CachingClient and cost nothing.
 */
public record LLMResponse(String text, int inputTokens, int outputTokens, boolean cached) {
    public LLMResponse(String text, int inputTokens, int outputTokens) {
        this(text, inputTokens, outputTokens, false);
    }

    public int tokens() { return inputTokens + outputTokens; }

    /** Same text, but marked as served from cache with zero tokens charged. */
    public LLMResponse asCached() { return new LLMResponse(text, 0, 0, true); }
}
