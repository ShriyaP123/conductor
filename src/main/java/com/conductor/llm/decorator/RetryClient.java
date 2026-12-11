package com.conductor.llm.decorator;

import com.conductor.llm.LLMClient;
import com.conductor.llm.LLMRequest;
import com.conductor.llm.LLMResponse;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** Decorator: if the provider throws, wait a little and try again (up to maxAttempts). */
public class RetryClient extends LLMClientDecorator {
    private final int maxAttempts;
    private final long backoffMs;
    private final Consumer<String> onRetry;
    private final AtomicInteger retries = new AtomicInteger();

    public RetryClient(LLMClient inner, int maxAttempts, long backoffMs, Consumer<String> onRetry) {
        super(inner);
        this.maxAttempts = Math.max(1, maxAttempts);
        this.backoffMs = backoffMs;
        this.onRetry = onRetry;
    }

    @Override
    public LLMResponse complete(LLMRequest request) {
        RuntimeException last = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return inner.complete(request);
            } catch (RuntimeException e) {
                last = e;
                if (attempt < maxAttempts) {
                    retries.incrementAndGet();
                    onRetry.accept("Attempt " + attempt + " of " + maxAttempts + " failed ("
                            + e.getMessage() + "); retrying");
                    pause(backoffMs * attempt);
                }
            }
        }
        throw last;
    }

    public int retryCount() { return retries.get(); }

    private static void pause(long ms) {
        if (ms <= 0) return;
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
