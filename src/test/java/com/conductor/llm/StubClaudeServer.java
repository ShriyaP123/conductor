package com.conductor.llm;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

/** Test helper: a local server that answers like the Claude API, so tests need no internet, key or money. */
class StubClaudeServer implements AutoCloseable {
    private static final String REPLY =
            "{\"content\":[{\"type\":\"text\",\"text\":\"stub answer\"}],\"usage\":{\"input_tokens\":30,\"output_tokens\":20}}";
    private final HttpServer server;
    final AtomicInteger requests = new AtomicInteger();

    StubClaudeServer() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", ex -> {
                ex.getRequestBody().readAllBytes();
                requests.incrementAndGet();
                byte[] out = REPLY.getBytes(StandardCharsets.UTF_8);
                ex.sendResponseHeaders(200, out.length);
                ex.getResponseBody().write(out);
                ex.close();
            });
            server.start();
        } catch (java.io.IOException e) { throw new IllegalStateException(e); }
    }

    String url() { return "http://127.0.0.1:" + server.getAddress().getPort() + "/"; }

    /** A factory whose "claude" provider talks to this stub; "openai" has the given key and points at nothing. */
    LLMClientFactory factory(String claudeKey, String openaiKey) {
        return new LLMClientFactory(new LLMClientFactory.Settings(
                claudeKey, "claude-haiku-4-5", url(), new Pricing(1, 5),
                openaiKey, "gpt-4o-mini", "http://127.0.0.1:1/", new Pricing(0.15, 0.6),
                3, 0));
    }

    @Override public void close() { server.stop(0); }
}
