package com.conductor.api;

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

    public RunController(RunService service, RunRepository repo, LLMClientFactory clients) {
        this.service = service;
        this.repo = repo;
        this.clients = clients;
    }

    /** agent: "auto" (default) or one of planner, researcher, coder, reviewer, summarizer, translator. */
    public record StartRequest(String goal, String provider, String agent, Boolean review) {}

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
        if (req.goal() == null || req.goal().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "goal must not be empty"));
        }
        try {
            long id = service.start(req.goal().trim(), req.provider(), req.agent(), Boolean.TRUE.equals(req.review()));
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
                long newId = service.start(r.goal(), r.provider(), r.agent(), false);
                return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of("id", newId));
            } catch (IllegalArgumentException e) {
                return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
            }
        }).orElse(ResponseEntity.notFound().build());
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
