package com.conductor.llm;

/** Token and cost report for one run, produced by TokenCountingClient. */
public record Usage(int inputTokens, int outputTokens, double costUsd, int calls, int cacheHits, int retries) {
    public static final Usage EMPTY = new Usage(0, 0, 0.0, 0, 0, 0);
}
