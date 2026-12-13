package com.conductor.persistence;

import com.conductor.llm.Usage;
import com.conductor.persistence.Models.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/** Fallback used only when MySQL is not reachable. History is lost when the server stops. */
public class InMemoryRunRepository implements RunRepository {
    private static class Row {
        final long id; final String goal, provider, createdAt;
        volatile String status = "RUNNING", finalAnswer, agent = "";
        volatile Usage usage = Usage.EMPTY;
        volatile Map<String, Usage> perAgent = Map.of();
        volatile DocumentRecord document;
        volatile List<com.conductor.llm.ImageData> images = List.of();
        final List<EventRecord> events = new CopyOnWriteArrayList<>();
        Row(long id, String goal, String provider) {
            this.id = id; this.goal = goal; this.provider = provider;
            this.createdAt = Instant.now().toString();
        }
    }

    private final AtomicLong nextId = new AtomicLong(1);
    private final Map<Long, Row> rows = new ConcurrentHashMap<>();

    @Override
    public long createRun(String goal, String provider) {
        long id = nextId.getAndIncrement();
        rows.put(id, new Row(id, goal, provider));
        return id;
    }

    @Override
    public void setAgent(long runId, String agent) { rows.get(runId).agent = agent; }

    @Override
    public void addEvent(long runId, String agentName, String status, String detail) {
        rows.get(runId).events.add(new EventRecord(agentName, status, detail, Instant.now().toString()));
    }

    @Override
    public void finishRun(long runId, String status, String finalAnswer, Usage usage, Map<String, Usage> perAgent) {
        Row r = rows.get(runId);
        r.status = status;
        r.finalAnswer = finalAnswer;
        r.usage = usage == null ? Usage.EMPTY : usage;
        r.perAgent = perAgent == null ? Map.of() : Map.copyOf(perAgent);
    }

    @Override
    public boolean deleteRun(long runId) { return rows.remove(runId) != null; }

    @Override
    public void setDocument(long runId, String name, String text) { rows.get(runId).document = new DocumentRecord(name, text); }

    @Override
    public Optional<DocumentRecord> getDocument(long runId) {
        Row r = rows.get(runId);
        return r == null ? Optional.empty() : Optional.ofNullable(r.document);
    }

    @Override
    public void setImages(long runId, List<com.conductor.llm.ImageData> images) { rows.get(runId).images = List.copyOf(images); }

    @Override
    public List<com.conductor.llm.ImageData> getImages(long runId) {
        Row r = rows.get(runId);
        return r == null ? List.of() : r.images;
    }

    @Override
    public List<RunSummary> listRuns() {
        List<RunSummary> out = new ArrayList<>();
        rows.values().stream().sorted(Comparator.comparingLong((Row r) -> r.id).reversed()).limit(50)
            .forEach(r -> out.add(new RunSummary(r.id, r.goal, r.provider, r.agent, r.status, r.createdAt, r.usage.costUsd())));
        return out;
    }

    @Override
    public Optional<RunDetail> getRun(long runId) {
        Row r = rows.get(runId);
        if (r == null) return Optional.empty();
        return Optional.of(new RunDetail(r.id, r.goal, r.provider, r.agent, r.status, r.finalAnswer,
                r.createdAt, r.usage, new ArrayList<>(r.events), r.perAgent,
                r.document == null ? null : r.document.name(), r.images.size()));
    }

    @Override
    public String storageName() { return "memory"; }
}
