package com.conductor.llm;

/**
 * PATTERN: Strategy.
 * Any AI provider (mock, OpenAI, Claude...) implements this one method.
 * Agents only know this interface, so providers can be swapped freely.
 */
public interface LLMClient {
    LLMResponse complete(LLMRequest request);
}
