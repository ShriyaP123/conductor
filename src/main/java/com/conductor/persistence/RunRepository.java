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
    void finishRun(long runId, String status, String finalAnswer, Usage usage);
    List<RunSummary> listRuns();
    Optional<RunDetail> getRun(long runId);
    /** "mysql" or "memory" - shown as a badge in the UI. */
    String storageName();
}
