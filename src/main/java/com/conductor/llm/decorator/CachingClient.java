package com.conductor.llm.decorator;

import com.conductor.llm.LLMClient;
import com.conductor.llm.LLMRequest;
import com.conductor.llm.LLMResponse;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Decorator: remembers answers, so a repeated request costs nothing and returns instantly. */
public class CachingClient extends LLMClientDecorator {
    private final Map<String, LLMResponse> cache = new ConcurrentHashMap<>();

    public CachingClient(LLMClient inner) { super(inner); }

    @Override
    public LLMResponse complete(LLMRequest request) {
        String key = request.systemPrompt() + "\u0001" + request.userPrompt();
        LLMResponse hit = cache.get(key);
        if (hit != null) return hit.asCached();          // zero tokens charged
        LLMResponse fresh = inner.complete(request);
        cache.put(key, fresh);
        return fresh;
    }

    public int size() { return cache.size(); }
}
