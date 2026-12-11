package com.conductor.llm;

import java.util.function.Supplier;

/** The fully decorated client for one run, plus a way to read that run's token/cost report. */
public record ClientStack(LLMClient client, Supplier<Usage> usage) {}
