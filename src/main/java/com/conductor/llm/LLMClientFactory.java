package com.conductor.llm;

import com.conductor.llm.decorator.BudgetLimitClient;
import com.conductor.llm.decorator.CachingClient;
import com.conductor.llm.decorator.ImageAttachingClient;
import com.conductor.llm.decorator.RetryClient;
import com.conductor.llm.decorator.TokenCountingClient;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * PATTERN: Factory.
 * Builds the right provider by name ("claude", "openai") and wraps it in the
 * decorator stack:  TokenCounting( Retry( Caching( provider ) ) ).
 * The Caching layer is shared between runs, so repeating a goal is free.
 */
public class LLMClientFactory {

    public record Settings(String claudeKey, String claudeModel, String claudeUrl, Pricing claudePrice,
                           String openaiKey, String openaiModel, String openaiUrl, Pricing openaiPrice,
                           int retryAttempts, long retryBackoffMs) {}

    public record ProviderInfo(String name, String label, boolean available, String note) {}

    private final Settings s;
    private final Map<String, LLMClient> sharedCached = new ConcurrentHashMap<>();

    public LLMClientFactory(Settings settings) { this.s = settings; }

    public List<ProviderInfo> providers() {
        return List.of(
            new ProviderInfo("claude", "Claude (" + s.claudeModel() + ")", has(s.claudeKey()),
                    has(s.claudeKey()) ? "Real API calls, billed" : "Add conductor.claude.api-key to secrets.properties"),
            new ProviderInfo("openai", "OpenAI (" + s.openaiModel() + ")", has(s.openaiKey()),
                    has(s.openaiKey()) ? "Real API calls, billed" : "Add conductor.openai.api-key to secrets.properties"));
    }

    /** The provider used when the caller does not choose one: the first one that has an API key. */
    public java.util.Optional<String> defaultProvider() {
        return providers().stream().filter(ProviderInfo::available).map(ProviderInfo::name).findFirst();
    }

    private String resolve(String provider) {
        if (provider != null && !provider.isBlank()) return provider.toLowerCase();
        return defaultProvider().orElseThrow(() -> new IllegalArgumentException(NO_PROVIDER));
    }

    public static final String NO_PROVIDER =
            "No AI provider is configured. Add a Claude or OpenAI API key to secrets.properties and restart the backend.";

    public boolean isAvailable(String name) {
        return providers().stream().anyMatch(p -> p.name().equals(name) && p.available());
    }

    /** @param onRetry called with a message each time RetryClient has to retry */
    public ClientStack create(String provider, Consumer<String> onRetry) {
        String name = resolve(provider);
        if (!isAvailable(name)) throw new IllegalArgumentException("Provider not available: " + name);

        LLMClient cached = sharedCached.computeIfAbsent(name, n -> new CachingClient(rawProvider(n)));
        RetryClient retry = new RetryClient(cached, s.retryAttempts(), s.retryBackoffMs(), onRetry);
        TokenCountingClient counter = new TokenCountingClient(retry, pricingFor(name), retry::retryCount);
        return new ClientStack(counter, counter::usage);
    }

    /**
     * Builds the clients for one run. Each agent key (an agent type, or "conductor" for the router) gets its
     * own stack  BudgetLimit( TokenCounting( Retry( Caching( provider ) ) ) ).
     * @param defaultProvider provider used by every agent that has no override
     * @param overrides       agent type to provider name, e.g. planner to openai and coder to claude (may be null)
     * @param maxCostUsd      stop the run when its total cost reaches this (0 = no limit)
     * @param maxTokens       stop the run when its total tokens reach this (0 = no limit)
     */
    public RunClients createRun(String defaultProvider, Map<String, String> overrides, double maxCostUsd,
                                int maxTokens, RunControl control, Consumer<String> onRetry) {
        return createRun(defaultProvider, overrides, maxCostUsd, maxTokens, control, onRetry, List.of());
    }

    /** @param images pictures the user attached; every agent (not the AI router) sends them with its request */
    public RunClients createRun(String defaultProvider, Map<String, String> overrides, double maxCostUsd,
                                int maxTokens, RunControl control, Consumer<String> onRetry, List<ImageData> images) {
        return new RunClients((key, run) -> {
            String name = providerFor(key, defaultProvider, overrides);
            if (!isAvailable(name)) throw new IllegalArgumentException("Provider not available: " + name);
            LLMClient cached = sharedCached.computeIfAbsent(name, n -> new CachingClient(rawProvider(n)));
            RetryClient retry = new RetryClient(cached, s.retryAttempts(), s.retryBackoffMs(), onRetry);
            TokenCountingClient counter = new TokenCountingClient(retry, pricingFor(name), retry::retryCount);
            LLMClient limited = new BudgetLimitClient(counter, control, run::total, maxCostUsd, maxTokens);
            boolean withImages = images != null && !images.isEmpty() && !key.equals("conductor");
            return new RunClients.Entry(withImages ? new ImageAttachingClient(limited, images) : limited, counter::usage);
        });
    }

    /** The provider an agent will use: its own choice if it has one, otherwise the default. */
    public String providerFor(String agentKey, String defaultProvider, Map<String, String> overrides) {
        String own = overrides == null ? null : overrides.get(agentKey);
        return own != null && !own.isBlank() ? own.toLowerCase() : resolve(defaultProvider);
    }

    /** The model name a provider is set up to use, for example claude-haiku-4-5. */
    public String modelOf(String provider) {
        return switch (provider) {
            case "claude" -> s.claudeModel();
            case "openai" -> s.openaiModel();
            default -> "";
        };
    }

    private LLMClient rawProvider(String name) {
        return switch (name) {
            case "claude" -> new ClaudeAdapter(s.claudeKey(), s.claudeModel(), s.claudeUrl());
            case "openai" -> new OpenAIAdapter(s.openaiKey(), s.openaiModel(), s.openaiUrl());
            default -> throw new IllegalArgumentException("Unknown provider: " + name);
        };
    }

    private Pricing pricingFor(String name) {
        return switch (name) {
            case "claude" -> s.claudePrice();
            case "openai" -> s.openaiPrice();
            default -> throw new IllegalArgumentException("Unknown provider: " + name);
        };
    }

    private static boolean has(String key) { return key != null && !key.isBlank(); }
}
