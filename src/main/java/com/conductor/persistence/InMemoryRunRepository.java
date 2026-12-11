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
    public void finishRun(long runId, String status, String finalAnswer, Usage usage) {
        Row r = rows.get(runId);
        r.status = status;
        r.finalAnswer = finalAnswer;
        r.usage = usage == null ? Usage.EMPTY : usage;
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
                r.createdAt, r.usage, new ArrayList<>(r.events)));
    }

    @Override
    public String storageName() { return "memory"; }
}
