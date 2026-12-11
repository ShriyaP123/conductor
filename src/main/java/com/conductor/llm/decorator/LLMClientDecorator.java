package com.conductor.llm.decorator;

import com.conductor.llm.LLMClient;

/**
 * PATTERN: Decorator (base class).
 * A decorator IS an LLMClient and HAS an LLMClient, so decorators can be stacked in any order
 * around any provider without the agents noticing.
 */
public abstract class LLMClientDecorator implements LLMClient {
    protected final LLMClient inner;

    protected LLMClientDecorator(LLMClient inner) { this.inner = inner; }
}
