package com.conductor.llm.decorator;

import com.conductor.llm.LLMClient;
import com.conductor.llm.LLMRequest;
import com.conductor.llm.LLMResponse;
import com.conductor.llm.Pricing;
import com.conductor.llm.Usage;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntSupplier;

/** Decorator: counts tokens, cache hits and cost for one run. One instance per run. */
public class TokenCountingClient extends LLMClientDecorator {
    private final Pricing pricing;
    private final IntSupplier retries;
    private final AtomicInteger in = new AtomicInteger(), out = new AtomicInteger();
    private final AtomicInteger calls = new AtomicInteger(), hits = new AtomicInteger();

    public TokenCountingClient(LLMClient inner, Pricing pricing, IntSupplier retries) {
        super(inner);
        this.pricing = pricing;
        this.retries = retries;
    }

    @Override
    public LLMResponse complete(LLMRequest request) {
        LLMResponse r = inner.complete(request);
        calls.incrementAndGet();
        if (r.cached()) hits.incrementAndGet();
        in.addAndGet(r.inputTokens());
        out.addAndGet(r.outputTokens());
        return r;
    }

    public Usage usage() {
        return new Usage(in.get(), out.get(), pricing.cost(in.get(), out.get()),
                calls.get(), hits.get(), retries.getAsInt());
    }
}
