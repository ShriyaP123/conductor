package com.conductor.llm;

import static org.junit.jupiter.api.Assertions.*;

import com.conductor.llm.decorator.CachingClient;
import com.conductor.llm.decorator.RetryClient;
import com.conductor.llm.decorator.TokenCountingClient;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Decorator pattern: each wrapper adds behaviour around any LLMClient. */
class DecoratorTest {
    private final LLMRequest req = new LLMRequest("You are a planner.", "Goal: test");

    @Test
    void retryRecoversWhenProviderFailsTwice() {
        List<String> messages = new ArrayList<>();
        RetryClient retry = new RetryClient(new FlakyMockProvider(new MockProvider(), 2), 3, 0, messages::add);

        LLMResponse r = retry.complete(req);

        assertTrue(r.text().startsWith("Plan for"));
        assertEquals(2, retry.retryCount());
        assertEquals(2, messages.size());
    }

    @Test
    void retryGivesUpAfterMaxAttempts() {
        RetryClient retry = new RetryClient(new FlakyMockProvider(new MockProvider(), 5), 3, 0, m -> {});
        assertThrows(IllegalStateException.class, () -> retry.complete(req));
        assertEquals(2, retry.retryCount());   // 3 attempts = 2 retries
    }

    @Test
    void cachingServesRepeatedRequestForFree() {
        CachingClient cache = new CachingClient(new MockProvider());

        LLMResponse first = cache.complete(req);
        LLMResponse second = cache.complete(req);

        assertFalse(first.cached());
        assertTrue(first.tokens() > 0);
        assertTrue(second.cached());
        assertEquals(0, second.tokens());
        assertEquals(first.text(), second.text());
        assertEquals(1, cache.size());
    }

    @Test
    void tokenCountingComputesCostAndCacheHits() {
        LLMClient fixed = r -> new LLMResponse("ok", 1_000_000, 500_000);
        TokenCountingClient counter = new TokenCountingClient(
                new CachingClient(fixed), new Pricing(1.0, 5.0), () -> 0);

        counter.complete(req);
        counter.complete(req);          // served from cache: no extra tokens

        Usage u = counter.usage();
        assertEquals(2, u.calls());
        assertEquals(1, u.cacheHits());
        assertEquals(1_000_000, u.inputTokens());
        assertEquals(500_000, u.outputTokens());
        assertEquals(3.5, u.costUsd(), 1e-9);   // $1 input + $2.50 output
    }

    @Test
    void decoratorsStackInAnyOrder() {
        RetryClient retry = new RetryClient(new CachingClient(new FlakyMockProvider(new MockProvider(), 1)), 2, 0, m -> {});
        TokenCountingClient counter = new TokenCountingClient(retry, Pricing.FREE, retry::retryCount);

        counter.complete(req);
        counter.complete(req);

        Usage u = counter.usage();
        assertEquals(1, u.retries());
        assertEquals(1, u.cacheHits());
        assertEquals(0.0, u.costUsd());
    }
}
