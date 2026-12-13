package com.conductor.llm;

import java.util.HashMap;
import java.util.Map;

/**
 * A mock that fails the first N attempts of every distinct request, then succeeds.
 * Test helper (not part of the app): used to prove the RetryClient decorator recovers from errors.
 */
public class FlakyMockProvider implements LLMClient {
    private final LLMClient delegate;
    private final int failuresPerRequest;
    private final Map<String, Integer> attempts = new HashMap<>();

    public FlakyMockProvider(LLMClient delegate, int failuresPerRequest) {
        this.delegate = delegate;
        this.failuresPerRequest = failuresPerRequest;
    }

    @Override
    public LLMResponse complete(LLMRequest r) {
        String key = r.systemPrompt() + "\u0001" + r.userPrompt();
        int n;
        synchronized (this) { n = attempts.merge(key, 1, Integer::sum); }
        if (n <= failuresPerRequest) {
            throw new IllegalStateException("Simulated network error (attempt " + n + ")");
        }
        synchronized (this) { attempts.remove(key); }
        return delegate.complete(r);
    }
}
