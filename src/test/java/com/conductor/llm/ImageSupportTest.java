package com.conductor.llm;

import static org.junit.jupiter.api.Assertions.*;

import com.conductor.llm.decorator.CachingClient;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Pasted screenshots: the adapters send them in each vendor's format, and the cache never mixes up two pictures. */
class ImageSupportTest {
    private static final String REPLY = "{\"content\":[{\"type\":\"text\",\"text\":\"ok\"}],"
            + "\"choices\":[{\"message\":{\"content\":\"ok\"}}],\"usage\":{\"input_tokens\":1,\"output_tokens\":1,\"prompt_tokens\":1,\"completion_tokens\":1}}";
    private HttpServer server;
    private final List<String> bodies = new ArrayList<>();
    private String url;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            bodies.add(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] out = REPLY.getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(200, out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        server.start();
        url = "http://127.0.0.1:" + server.getAddress().getPort() + "/";
    }

    @AfterEach
    void stop() { server.stop(0); }

    private final ImageData pic = new ImageData("image/png", "QUJD");

    @Test
    void claudeGetsAnImageBlockThenTheText() {
        new ClaudeAdapter("k", "claude-haiku-4-5", url).complete(new LLMRequest("sys", "what is this?", List.of(pic)));
        String body = bodies.get(0);
        assertTrue(body.contains("\"type\":\"image\"") && body.contains("\"media_type\":\"image/png\"") && body.contains("\"data\":\"QUJD\""));
        assertTrue(body.indexOf("\"type\":\"image\"") < body.indexOf("what is this?"));
    }

    @Test
    void openAiGetsAnImageUrl() {
        new OpenAIAdapter("k", "gpt-4o-mini", url).complete(new LLMRequest("sys", "what is this?", List.of(pic)));
        assertTrue(bodies.get(0).contains("data:image/png;base64,QUJD"));
    }

    @Test
    void requestsWithoutImagesStayPlainText() {
        new ClaudeAdapter("k", "m", url).complete(new LLMRequest("sys", "hello"));
        assertFalse(bodies.get(0).contains("\"type\":\"image\""));
    }

    @Test
    void theCacheDoesNotShareAnAnswerBetweenDifferentPictures() {
        CachingClient cache = new CachingClient(new ClaudeAdapter("k", "m", url));
        cache.complete(new LLMRequest("s", "q", List.of(new ImageData("image/png", "AAAA"))));
        cache.complete(new LLMRequest("s", "q", List.of(new ImageData("image/png", "BBBB"))));
        cache.complete(new LLMRequest("s", "q", List.of(new ImageData("image/png", "AAAA"))));   // same picture: cached
        assertEquals(2, bodies.size());
    }

    @Test
    void badImagesAreRejectedWithAClearMessage() {
        assertThrows(IllegalArgumentException.class, () -> ImageData.validate(List.of(new ImageData("application/pdf", "QUJD"))));
        assertThrows(IllegalArgumentException.class, () -> ImageData.validate(List.of(pic, pic, pic, pic, pic)));
        assertDoesNotThrow(() -> ImageData.validate(List.of(pic)));
    }

    @Test
    void imagesAreStoredWithTheRun() {
        var repo = new com.conductor.persistence.InMemoryRunRepository();
        long id = repo.createRun("what is this?", "claude");
        repo.setImages(id, List.of(pic));
        assertEquals(1, repo.getRun(id).orElseThrow().imageCount());
        assertEquals(pic, repo.getImages(id).get(0));
    }
}
