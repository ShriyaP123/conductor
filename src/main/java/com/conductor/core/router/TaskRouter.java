package com.conductor.core.router;

/**
 * PATTERN: Strategy.
 * Decides which single agent should handle a request. Implementations can be swapped:
 * KeywordRouter (free, offline) or LLMRouter (asks the AI to classify the request).
 */
public interface TaskRouter {
    Route route(String request);
}
