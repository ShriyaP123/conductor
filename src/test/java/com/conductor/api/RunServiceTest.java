package com.conductor.api;

import static org.junit.jupiter.api.Assertions.*;

import com.conductor.llm.LLMClientFactory;
import com.conductor.llm.Pricing;
import com.conductor.persistence.InMemoryRunRepository;
import com.conductor.persistence.Models.RunDetail;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A whole run with two providers, against a local fake AI server (no internet, key or money). */
class RunServiceTest {
    // Valid as a Claude reply and as an OpenAI reply, so one stub serves both providers
    private static final String REPLY = "{\"content\":[{\"type\":\"text\",\"text\":\"stub answer\"}],"
            + "\"usage\":{\"input_tokens\":30,\"output_tokens\":20},"
            + "\"choices\":[{\"message\":{\"content\":\"stub answer\"}}],"
            + "\"usage\":{\"input_tokens\":30,\"output_tokens\":20,\"prompt_tokens\":30,\"completion_tokens\":20}}";

    private HttpServer server;
    private InMemoryRunRepository repo;
    private RunService service;
    private RunController controller;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            ex.getRequestBody().readAllBytes();
            byte[] out = REPLY.getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(200, out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        server.start();
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/";
        var factory = new LLMClientFactory(new LLMClientFactory.Settings(
                "k1", "claude-haiku-4-5", url, new Pricing(1, 5),
                "k2", "gpt-4o-mini", url, new Pricing(0.15, 0.6), 1, 0));
        repo = new InMemoryRunRepository();
        service = new RunService(factory, repo, 2, "keyword");
        controller = new RunController(service, repo, factory, 60000);
    }

    @AfterEach
    void tearDown() { server.stop(0); }

    private RunDetail waitFor(long id) throws Exception {
        for (int i = 0; i < 100; i++) {
            RunDetail r = repo.getRun(id).orElseThrow();
            if (!r.status().equals("RUNNING")) return r;
            Thread.sleep(50);
        }
        throw new AssertionError("run did not finish");
    }

    @Test
    void twoStepRunRecordsTheProviderOfEveryAgent() throws Exception {
        long id = service.start(new RunService.Options(
                "Summarize this pdf and write a java code for listing all verbs", "claude", "auto", false,
                Map.of("summarizer", "openai", "coder", "claude"), null, null, null, null));
        RunDetail run = waitFor(id);

        assertEquals("COMPLETED", run.status());
        assertEquals("summarizer:openai+coder:claude", run.agent());
        var assigned = run.events().stream().filter(e -> e.status().equals("ASSIGNED")).toList();
        assertEquals("openai|gpt-4o-mini", assigned.stream().filter(e -> e.agentName().equals("Summarizer")).findFirst().orElseThrow().detail());
        assertEquals("claude|claude-haiku-4-5", assigned.stream().filter(e -> e.agentName().equals("Coder")).findFirst().orElseThrow().detail());
        assertTrue(run.perAgent().containsKey("summarizer") && run.perAgent().containsKey("coder"));
        assertTrue(run.finalAnswer().contains("## Summarizer") && run.finalAnswer().contains("## Coder"));
    }

    @Test
    void replayRoutesAgainInsteadOfKeepingOnlyTheFirstAgent() throws Exception {
        long id = service.start(new RunService.Options(
                "Summarize this pdf and write a java code for listing all verbs", "claude", "auto", false,
                Map.of("summarizer", "openai"), null, null, null, null));
        waitFor(id);

        @SuppressWarnings("unchecked")
        var body = (Map<String, Object>) controller.replay(id).getBody();
        RunDetail again = waitFor(((Number) body.get("id")).longValue());
        assertEquals("summarizer:openai+coder:claude", again.agent());
    }

    @Test
    void anAgentPickedByTheUserStaysPickedOnReplay() throws Exception {
        long id = service.start(RunService.Options.of("Write a poem", "claude", "coder", false));
        waitFor(id);

        @SuppressWarnings("unchecked")
        var body = (Map<String, Object>) controller.replay(id).getBody();
        assertEquals("coder:claude", waitFor(((Number) body.get("id")).longValue()).agent());
    }

    @Test
    void editAndRunKeepsTheEarlierAttachmentsWithANewPrompt() throws Exception {
        var pic = new com.conductor.llm.ImageData("image/png", "QUJD");
        long id = service.start(new RunService.Options("Summarize it", "claude", "auto", false, null, null, null,
                "notes.pdf", "pdf text", java.util.List.of(pic)));
        waitFor(id);

        var req = new RunController.StartRequest("Now translate it into Spanish", "claude", "auto", false, null, null, null,
                null, null, null, id, true, true);
        @SuppressWarnings("unchecked")
        var body = (Map<String, Object>) controller.start(req).getBody();
        long newId = ((Number) body.get("id")).longValue();
        RunDetail again = waitFor(newId);

        assertEquals("Now translate it into Spanish", again.goal());
        assertEquals("notes.pdf", again.documentName());
        assertEquals(1, again.imageCount());
        assertEquals("pdf text", repo.getDocument(newId).orElseThrow().text());
    }

    @Test
    void editAndRunCanDropTheEarlierAttachments() throws Exception {
        long id = service.start(new RunService.Options("Summarize it", "claude", "auto", false, null, null, null,
                "notes.pdf", "pdf text", java.util.List.of()));
        waitFor(id);

        var req = new RunController.StartRequest("A plain question", "claude", "auto", false, null, null, null,
                null, null, null, id, false, false);
        @SuppressWarnings("unchecked")
        var body = (Map<String, Object>) controller.start(req).getBody();
        assertNull(waitFor(((Number) body.get("id")).longValue()).documentName());
    }
}
