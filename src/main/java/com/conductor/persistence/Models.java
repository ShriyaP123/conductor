package com.conductor.persistence;

import com.conductor.llm.Usage;
import java.util.List;

/** MODEL layer (MVC): plain data objects returned by the repository and sent to the UI as JSON. */
public final class Models {
    private Models() {}

    /** agent = the agent the Conductor routed this request to (e.g. "coder"); empty until routed. */
    public record RunSummary(long id, String goal, String provider, String agent, String status,
                             String createdAt, double costUsd) {}

    public record EventRecord(String agentName, String status, String detail, String createdAt) {}

    public record RunDetail(long id, String goal, String provider, String agent, String status,
                            String finalAnswer, String createdAt, Usage usage, List<EventRecord> events,
                            java.util.Map<String, Usage> perAgent,
                            String documentName, int imageCount) {}

    /** A document (PDF text) attached to a run. Kept so that the run can be replayed. */
    public record DocumentRecord(String name, String text) {}
}
