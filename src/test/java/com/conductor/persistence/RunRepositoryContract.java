package com.conductor.persistence;

import static org.junit.jupiter.api.Assertions.*;

import com.conductor.llm.Usage;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Repository pattern: every implementation must behave the same behind the RunRepository interface. */
abstract class RunRepositoryContract {
    protected abstract RunRepository repo();

    @Test
    void storesARunItsEventsAndItsPerAgentUsage() {
        RunRepository repo = repo();
        long id = repo.createRun("Explain caching", "claude");
        repo.setAgent(id, "researcher+coder");
        repo.addEvent(id, "Conductor", "ROUTED", "Researcher, then Coder agents");
        repo.addEvent(id, "Researcher", "START", "working...");
        Usage researcher = new Usage(100, 40, 0.002, 1, 0, 0);
        Usage coder = new Usage(200, 80, 0.004, 1, 0, 1);
        repo.finishRun(id, "COMPLETED", "the answer", new Usage(300, 120, 0.006, 2, 0, 1),
                Map.of("researcher", researcher, "coder", coder));

        var run = repo.getRun(id).orElseThrow();
        assertEquals("Explain caching", run.goal());
        assertEquals("researcher+coder", run.agent());
        assertEquals("COMPLETED", run.status());
        assertEquals("the answer", run.finalAnswer());
        assertEquals(2, run.events().size());
        assertEquals("ROUTED", run.events().get(0).status());
        assertEquals(300, run.usage().inputTokens());
        assertEquals(2, run.perAgent().size());
        assertEquals(200, run.perAgent().get("coder").inputTokens());
        assertEquals(1, run.perAgent().get("coder").retries());
    }

    @Test
    void listsNewestRunsFirst() {
        RunRepository repo = repo();
        long a = repo.createRun("first", "claude");
        long b = repo.createRun("second", "claude");
        var ids = repo.listRuns().stream().map(Models.RunSummary::id).toList();
        assertTrue(ids.indexOf(b) < ids.indexOf(a));
    }

    @Test
    void deleteRemovesTheRunAndItsEvents() {
        RunRepository repo = repo();
        long id = repo.createRun("to delete", "claude");
        repo.addEvent(id, "Researcher", "START", "working...");

        assertTrue(repo.deleteRun(id));
        assertTrue(repo.getRun(id).isEmpty());
        assertTrue(repo.listRuns().stream().noneMatch(r -> r.id() == id));
        assertFalse(repo.deleteRun(id));                  // already gone
    }

    @Test
    void unknownRunIsEmpty() {
        assertTrue(repo().getRun(987654321L).isEmpty());
    }

    @Test
    void storesAnAttachedDocumentAndRemovesItWithTheRun() {
        RunRepository repo = repo();
        long id = repo.createRun("Summarize this document.", "claude");
        assertTrue(repo.getDocument(id).isEmpty());
        repo.setDocument(id, "notes.pdf", "body text");

        assertEquals("notes.pdf", repo.getRun(id).orElseThrow().documentName());
        assertEquals("body text", repo.getDocument(id).orElseThrow().text());
        repo.deleteRun(id);
        assertTrue(repo.getDocument(id).isEmpty());
    }

    @Test
    void storesAttachedImagesWithTheRun() {
        RunRepository repo = repo();
        long id = repo.createRun("what is this?", "claude");
        assertTrue(repo.getImages(id).isEmpty());
        var pic = new com.conductor.llm.ImageData("image/jpeg", "QUJDREVG");
        repo.setImages(id, java.util.List.of(pic, pic));

        assertEquals(2, repo.getRun(id).orElseThrow().imageCount());
        assertEquals(pic, repo.getImages(id).get(1));
    }
}
