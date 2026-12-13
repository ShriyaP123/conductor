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
        String key = request.systemPrompt() + "\u0001" + request.userPrompt() + "\u0001" + imagesKey(request);
        LLMResponse hit = cache.get(key);
        if (hit != null) return hit.asCached();          // zero tokens charged
        LLMResponse fresh = inner.complete(request);
        cache.put(key, fresh);
        return fresh;
    }

    /** Two requests with different pictures must not share an answer. */
    private static String imagesKey(LLMRequest r) {
        if (r.images() == null || r.images().isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (var i : r.images()) sb.append(i.mediaType()).append(i.data().length()).append(i.data().hashCode()).append(";");
        return sb.toString();
    }

    public int size() { return cache.size(); }
}
