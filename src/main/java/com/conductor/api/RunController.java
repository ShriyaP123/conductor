package com.conductor.api;

import com.conductor.document.PdfTextExtractor;
import com.conductor.llm.LLMClientFactory;
import com.conductor.llm.LLMClientFactory.ProviderInfo;
import com.conductor.persistence.Models.*;
import com.conductor.persistence.RunRepository;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** CONTROLLER layer (MVC): REST endpoints that the React UI calls. */
@RestController
@RequestMapping("/api")
public class RunController {
    private final RunService service;
    private final RunRepository repo;
    private final LLMClientFactory clients;

    private final PdfTextExtractor pdf;

    public RunController(RunService service, RunRepository repo, LLMClientFactory clients,
                         @org.springframework.beans.factory.annotation.Value("${conductor.pdf.max-chars:60000}") int pdfMaxChars) {
        this.service = service;
        this.repo = repo;
        this.clients = clients;
        this.pdf = new PdfTextExtractor(pdfMaxChars);
    }

    /** Reads the text of an uploaded PDF. Nothing is stored; the text is sent back with the run request. */
    @PostMapping(value = "/documents", consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> upload(@RequestParam("file") org.springframework.web.multipart.MultipartFile file) {
        try {
            var out = pdf.extract(file.getBytes());
            String name = file.getOriginalFilename() == null ? "document.pdf" : file.getOriginalFilename();
            return ResponseEntity.ok(new UploadedDocument(name, out.pages(), out.text().length(),
                    out.text().length() / 4, out.truncated(), out.text()));
        } catch (PdfTextExtractor.PdfException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (java.io.IOException e) {
            return ResponseEntity.badRequest().body(Map.of("error", "The file could not be read."));
        }
    }

    /** agent: "auto" (default) or one of planner, researcher, coder, reviewer, summarizer, translator. */
    /**
     * agentProviders: optional provider per agent (e.g. {"planner":"openai","coder":"claude"}).
     * maxCostUsd / maxTokens: optional budget; the run stops when it is reached.
     */
    public record StartRequest(String goal, String provider, String agent, Boolean review,
                               java.util.Map<String, String> agentProviders, Double maxCostUsd, Integer maxTokens,
                               String documentName, String document, java.util.List<com.conductor.llm.ImageData> images,
                               Long reuseFrom, Boolean reuseDocument, Boolean reuseImages) {}

    /** Result of uploading a PDF: its text, which the browser sends back with the run request. */
    public record UploadedDocument(String name, int pages, int chars, int approxTokens, boolean truncated, String text) {}

    private static final int MAX_DOCUMENT_CHARS = 200_000;

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok", "storage", repo.storageName());
    }

    @GetMapping("/providers")
    public List<ProviderInfo> providers() {
        return clients.providers();
    }

    @PostMapping("/runs")
    public ResponseEntity<?> start(@RequestBody StartRequest req) {
        // "Edit and run": keep the PDF and/or images of an earlier run, so only the prompt needs to change
        String documentName = req.documentName();
        String document = req.document();
        var images = req.images();
        if (req.reuseFrom() != null) {
            if (Boolean.TRUE.equals(req.reuseDocument()) && (document == null || document.isBlank())) {
                var old = repo.getDocument(req.reuseFrom());
                if (old.isPresent()) { documentName = old.get().name(); document = old.get().text(); }
            }
            if (Boolean.TRUE.equals(req.reuseImages()) && (images == null || images.isEmpty())) {
                images = repo.getImages(req.reuseFrom());
            }
        }
        boolean hasDocument = document != null && !document.isBlank();
        boolean hasImages = images != null && !images.isEmpty();
        if ((req.goal() == null || req.goal().isBlank()) && !hasDocument && !hasImages) {
            return ResponseEntity.badRequest().body(Map.of("error", "Type what you need, or attach a PDF or an image."));
        }
        if (hasDocument && document.length() > MAX_DOCUMENT_CHARS) {
            return ResponseEntity.badRequest().body(Map.of("error", "The document is too long."));
        }
        String goal = (req.goal() == null || req.goal().isBlank()) ? (hasDocument ? "Summarize this document." : "Describe this image.") : req.goal().trim();
        try {
            long id = service.start(new RunService.Options(goal, req.provider(), req.agent(),
                    Boolean.TRUE.equals(req.review()), req.agentProviders(), req.maxCostUsd(), req.maxTokens(),
                    hasDocument ? documentName : null, hasDocument ? document : null,
                    hasImages ? images : java.util.List.of()));
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of("id", id));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/agents")
    public List<String> agents() {
        return com.conductor.agent.AgentFactory.TYPES;
    }

    /** Replay: run the same goal, provider and agent again (cached answers make it free and instant). */
    @PostMapping("/runs/{id}/replay")
    public ResponseEntity<?> replay(@PathVariable long id) {
        return repo.getRun(id).<ResponseEntity<?>>map(r -> {
            try {
                var doc = repo.getDocument(id);
                // r.agent() looks like "summarizer:openai+coder:claude" (older runs: "summarizer")
                String[] steps = r.agent() == null || r.agent().isBlank() ? new String[0] : r.agent().split("\\+");
                Map<String, String> perAgent = new java.util.HashMap<>();
                for (String s : steps) {
                    String[] ap = s.split(":");
                    if (ap.length == 2) perAgent.put(ap[0], ap[1]);
                }
                // Only a run whose agent the user picked is replayed with that agent; otherwise Conductor routes it again.
                boolean userPicked = r.events().stream().anyMatch(e -> e.status().equals("ROUTED") && e.detail().contains("chosen by the user"));
                String forced = userPicked && steps.length == 1 ? steps[0].split(":")[0] : null;
                long newId = service.start(new RunService.Options(r.goal(), r.provider(), forced, false,
                        perAgent.isEmpty() ? null : perAgent, null, null,
                        doc.map(d -> d.name()).orElse(null), doc.map(d -> d.text()).orElse(null), repo.getImages(id)));
                return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of("id", newId));
            } catch (IllegalArgumentException e) {
                return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
            }
        }).orElse(ResponseEntity.notFound().build());
    }

    /** Stops a running run before its next AI call. */
    @PostMapping("/runs/{id}/cancel")
    public ResponseEntity<?> cancel(@PathVariable long id) {
        if (service.cancel(id)) return ResponseEntity.accepted().body(Map.of("cancelling", true));
        return repo.getRun(id).<ResponseEntity<?>>map(r -> ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("error", "Run " + id + " is not running")))
                .orElse(ResponseEntity.notFound().build());
    }

    /** Deletes a finished run (and its events) from the history. */
    @DeleteMapping("/runs/{id}")
    public ResponseEntity<?> delete(@PathVariable long id) {
        return switch (service.delete(id)) {
            case DELETED -> ResponseEntity.noContent().build();
            case NOT_FOUND -> ResponseEntity.notFound().build();
            case STILL_RUNNING -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "Run " + id + " is still running; cancel it first"));
        };
    }

    private static final java.util.concurrent.ExecutorService STREAMS = java.util.concurrent.Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "sse-stream");
        t.setDaemon(true);
        return t;
    });

    /**
     * Server-sent events: the server PUSHES the run to the browser whenever a new event or status arrives
     * (event "update", data = the run as JSON), then sends "end" and closes. Replaces the 700 ms polling.
     */
    @GetMapping(value = "/runs/{id}/stream", produces = org.springframework.http.MediaType.TEXT_EVENT_STREAM_VALUE)
    public org.springframework.web.servlet.mvc.method.annotation.SseEmitter stream(@PathVariable long id) {
        var emitter = new org.springframework.web.servlet.mvc.method.annotation.SseEmitter(10 * 60_000L);
        STREAMS.submit(() -> {
            try {
                int sentEvents = -1;
                String sentStatus = null;
                while (true) {
                    var detail = service.get(id);
                    if (detail.isEmpty()) { emitter.complete(); return; }
                    RunDetail d = detail.get();
                    if (d.events().size() != sentEvents || !d.status().equals(sentStatus)) {
                        emitter.send(org.springframework.web.servlet.mvc.method.annotation.SseEmitter.event()
                                .name("update").data(d, org.springframework.http.MediaType.APPLICATION_JSON));
                        sentEvents = d.events().size();
                        sentStatus = d.status();
                    }
                    if (!"RUNNING".equals(d.status())) {
                        emitter.send(org.springframework.web.servlet.mvc.method.annotation.SseEmitter.event().name("end").data("end"));
                        emitter.complete();
                        return;
                    }
                    Thread.sleep(200);
                }
            } catch (Exception e) {
                emitter.complete();       // the browser closed the page, or the server is stopping
            }
        });
        return emitter;
    }

    @GetMapping("/runs")
    public List<RunSummary> list() {
        return repo.listRuns();
    }

    @GetMapping("/runs/{id}")
    public ResponseEntity<RunDetail> get(@PathVariable long id) {
        return repo.getRun(id).map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }
}
