package com.conductor.core.router;

/**
 * PATTERN: Strategy.
 * Decides which single agent should handle a request. Implementations can be swapped:
 * KeywordRouter (free, offline) or LLMRouter (asks the AI to classify the request).
 */
public interface TaskRouter {
    Route route(String request);

    /**
     * The agents a request needs, in order. Almost always one. A request that clearly asks for several
     * steps ("research X, then write the code") returns a short list. Only the agents needed are listed.
     */
    default java.util.List<Route> routeAll(String request) { return java.util.List.of(route(request)); }
}
