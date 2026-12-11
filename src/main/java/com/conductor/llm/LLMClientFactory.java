package com.conductor.llm;

import com.conductor.llm.decorator.CachingClient;
import com.conductor.llm.decorator.RetryClient;
import com.conductor.llm.decorator.TokenCountingClient;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * PATTERN: Factory.
 * Builds the right provider by name ("mock", "flaky", "claude", "openai") and wraps it in the
 * decorator stack:  TokenCounting( Retry( Caching( provider ) ) ).
 * The Caching layer is shared between runs, so repeating a goal is free.
 */
public class LLMClientFactory {

    public record Settings(String claudeKey, String claudeModel, String claudeUrl, Pricing claudePrice,
                           String openaiKey, String openaiModel, String openaiUrl, Pricing openaiPrice,
                           long mockDelayMs, int flakyFailures, int retryAttempts, long retryBackoffMs) {}

    public record ProviderInfo(String name, String label, boolean available, String note) {}

    private final Settings s;
    private final Map<String, LLMClient> sharedCached = new ConcurrentHashMap<>();

    public LLMClientFactory(Settings settings) { this.s = settings; }

    public List<ProviderInfo> providers() {
        return List.of(
            new ProviderInfo("mock", "Mock (free, offline)", true, "Canned answers, no cost"),
            new ProviderInfo("flaky", "Flaky mock (demo retries)", true,
                    "Fails " + s.flakyFailures() + "x per call; RetryClient recovers"),
            new ProviderInfo("claude", "Claude (" + s.claudeModel() + ")", has(s.claudeKey()),
                    has(s.claudeKey()) ? "Real API calls, billed" : "Set ANTHROPIC_API_KEY to enable"),
            new ProviderInfo("openai", "OpenAI (" + s.openaiModel() + ")", has(s.openaiKey()),
                    has(s.openaiKey()) ? "Real API calls, billed" : "Set OPENAI_API_KEY to enable"));
    }

    public boolean isAvailable(String name) {
        return providers().stream().anyMatch(p -> p.name().equals(name) && p.available());
    }

    /** @param onRetry called with a message each time RetryClient has to retry */
    public ClientStack create(String provider, Consumer<String> onRetry) {
        String name = provider == null ? "mock" : provider.toLowerCase();
        if (!isAvailable(name)) throw new IllegalArgumentException("Provider not available: " + name);

        LLMClient cached = sharedCached.computeIfAbsent(name, n -> new CachingClient(rawProvider(n)));
        RetryClient retry = new RetryClient(cached, s.retryAttempts(), s.retryBackoffMs(), onRetry);
        TokenCountingClient counter = new TokenCountingClient(retry, pricingFor(name), retry::retryCount);
        return new ClientStack(counter, counter::usage);
    }

    private LLMClient rawProvider(String name) {
        return switch (name) {
            case "mock"   -> new MockProvider(s.mockDelayMs());
            case "flaky"  -> new FlakyMockProvider(new MockProvider(s.mockDelayMs()), s.flakyFailures());
            case "claude" -> new ClaudeAdapter(s.claudeKey(), s.claudeModel(), s.claudeUrl());
            case "openai" -> new OpenAIAdapter(s.openaiKey(), s.openaiModel(), s.openaiUrl());
            default -> throw new IllegalArgumentException("Unknown provider: " + name);
        };
    }

    private Pricing pricingFor(String name) {
        return switch (name) {
            case "claude" -> s.claudePrice();
            case "openai" -> s.openaiPrice();
            default -> Pricing.FREE;
        };
    }

    private static boolean has(String key) { return key != null && !key.isBlank(); }
}
