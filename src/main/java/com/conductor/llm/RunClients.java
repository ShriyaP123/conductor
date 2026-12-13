package com.conductor.llm;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * The AI clients for ONE run. Every agent gets its own fully decorated client, so each agent can use
 * a different provider and its tokens and cost are counted separately (the per-agent report).
 */
public class RunClients {
    /** Builds the client for one agent key, e.g. "coder" or "conductor" (the router). */
    public interface Builder { Entry build(String key, RunClients run); }

    public record Entry(LLMClient client, Supplier<Usage> usage) {}

    private final Builder builder;
    private final Map<String, Entry> entries = new ConcurrentHashMap<>();

    public RunClients(Builder builder) { this.builder = builder; }

    public LLMClient client(String key) {
        return entries.computeIfAbsent(key, k -> builder.build(k, this)).client();
    }

    /** Tokens, cost, calls, cache hits and retries of every agent that was used, by agent. */
    public Map<String, Usage> perAgent() {
        Map<String, Usage> out = new TreeMap<>();
        entries.forEach((k, e) -> out.put(k, e.usage().get()));
        return out;
    }

    /** The whole run's usage: the sum over all agents. */
    public Usage total() {
        int in = 0, out = 0, calls = 0, hits = 0, retries = 0;
        double cost = 0;
        for (Entry e : entries.values()) {
            Usage u = e.usage().get();
            in += u.inputTokens(); out += u.outputTokens(); cost += u.costUsd();
            calls += u.calls(); hits += u.cacheHits(); retries += u.retries();
        }
        return new Usage(in, out, cost, calls, hits, retries);
    }
}
