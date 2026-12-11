package com.conductor.llm;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Adapter pattern: vendor JSON is converted to/from our LLMRequest/LLMResponse (tested with a local stub server). */
class AdapterTest {
    private HttpServer server;
    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private final AtomicReference<String> lastAuth = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String reply = "";

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            lastBody.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            lastAuth.set(ex.getRequestHeaders().getFirst("x-api-key") != null
                    ? ex.getRequestHeaders().getFirst("x-api-key")
                    : ex.getRequestHeaders().getFirst("Authorization"));
            byte[] out = reply.getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(status, out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        server.start();
    }

    @AfterEach
    void stop() { server.stop(0); }

    private String url() { return "http://127.0.0.1:" + server.getAddress().getPort() + "/"; }

    @Test
    void claudeAdapterTranslatesRequestAndResponse() {
        reply = "{\"content\":[{\"type\":\"text\",\"text\":\"Hello from Claude\"}],"
              + "\"usage\":{\"input_tokens\":12,\"output_tokens\":7}}";
        ClaudeAdapter adapter = new ClaudeAdapter("sk-test", "claude-haiku-4-5", url());

        LLMResponse r = adapter.complete(new LLMRequest("You are a coder.", "Write code"));

        assertEquals("Hello from Claude", r.text());
        assertEquals(12, r.inputTokens());
        assertEquals(7, r.outputTokens());
        assertEquals("sk-test", lastAuth.get());
        assertTrue(lastBody.get().contains("\"system\":\"You are a coder.\""));
        assertTrue(lastBody.get().contains("\"model\":\"claude-haiku-4-5\""));
    }

    @Test
    void openAiAdapterTranslatesRequestAndResponse() {
        reply = "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"Hello from OpenAI\"}}],"
              + "\"usage\":{\"prompt_tokens\":20,\"completion_tokens\":9}}";
        OpenAIAdapter adapter = new OpenAIAdapter("sk-oa", "gpt-4o-mini", url());

        LLMResponse r = adapter.complete(new LLMRequest("You are a planner.", "Plan it"));

        assertEquals("Hello from OpenAI", r.text());
        assertEquals(20, r.inputTokens());
        assertEquals(9, r.outputTokens());
        assertEquals("Bearer sk-oa", lastAuth.get());
        assertTrue(lastBody.get().contains("\"role\":\"system\""));
        assertTrue(lastBody.get().contains("\"role\":\"user\""));
    }

    @Test
    void httpErrorsBecomeExceptionsSoRetryCanHandleThem() {
        status = 429;
        reply = "{\"error\":\"rate limited\"}";
        ClaudeAdapter adapter = new ClaudeAdapter("sk-test", "m", url());

        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> adapter.complete(new LLMRequest("s", "u")));
        assertTrue(e.getMessage().contains("429"));
    }
}
