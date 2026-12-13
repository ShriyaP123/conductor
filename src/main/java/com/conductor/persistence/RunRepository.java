package com.conductor.persistence;

import com.conductor.llm.Usage;
import com.conductor.persistence.Models.*;
import java.util.List;
import java.util.Optional;

/**
 * Repository (DAO) interface: hides WHERE run history is stored.
 * Implementations: MySqlRunRepository (real) and InMemoryRunRepository (fallback).
 * The rest of the app only depends on this interface.
 */
public interface RunRepository {
    long createRun(String goal, String provider);
    void setAgent(long runId, String agent);
    void addEvent(long runId, String agentName, String status, String detail);
    /** @param perAgent usage broken down by agent (may be null) */
    void finishRun(long runId, String status, String finalAnswer, Usage usage, java.util.Map<String, Usage> perAgent);

    default void finishRun(long runId, String status, String finalAnswer, Usage usage) {
        finishRun(runId, status, finalAnswer, usage, java.util.Map.of());
    }

    /** Removes a run and its events. @return false if there was no such run */
    boolean deleteRun(long runId);

    /** Remembers the document attached to a run (so a replay uses the same one). */
    void setDocument(long runId, String name, String text);

    Optional<Models.DocumentRecord> getDocument(long runId);

    /** Remembers the pictures attached to a run (so a replay uses the same ones). */
    void setImages(long runId, List<com.conductor.llm.ImageData> images);

    List<com.conductor.llm.ImageData> getImages(long runId);
    List<RunSummary> listRuns();
    Optional<RunDetail> getRun(long runId);
    /** "mysql" or "memory" - shown as a badge in the UI. */
    String storageName();
}
