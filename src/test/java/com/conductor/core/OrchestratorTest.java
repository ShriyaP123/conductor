package com.conductor.core;

import static org.junit.jupiter.api.Assertions.*;

import com.conductor.agent.AgentFactory;
import com.conductor.core.router.KeywordRouter;
import com.conductor.event.AgentEvent;
import com.conductor.event.EventBus;
import com.conductor.llm.LLMClient;
import com.conductor.llm.LLMResponse;
import com.conductor.llm.MockProvider;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Mediator + Strategy (router) + Command + Chain of Responsibility + Observer working together. */
class OrchestratorTest {

    private record Run(Orchestrator orchestrator, List<AgentEvent> events, String answer) {}

    private Run run(String request, LLMClient client, boolean review, String forcedAgent) {
        List<AgentEvent> events = new ArrayList<>();
        EventBus bus = new EventBus();
        bus.subscribe(events::add);                                  // Observer
        Orchestrator o = new Orchestrator(new AgentFactory(client), bus, new KeywordRouter(), 2, review);
        String answer = o.run(request, o.route(request, forcedAgent));
        return new Run(o, events, answer);
    }

    private Run run(String request, boolean review) { return run(request, new MockProvider(), review, null); }

    private List<String> doneOrder(List<AgentEvent> events) {
        return events.stream().filter(e -> e.status().equals("DONE")).map(AgentEvent::agentName).toList();
    }

    private long count(List<AgentEvent> events, String status) {
        return events.stream().filter(e -> e.status().equals(status)).count();
    }

    @Test
    void researchRequestRunsOnlyTheResearcher() {
        Run r = run("Explain how microservices communicate", false);

        assertEquals(List.of("Researcher"), doneOrder(r.events()));
        assertEquals("ROUTED", r.events().get(0).status());
        assertTrue(r.events().get(0).detail().startsWith("Researcher agent"));
        assertTrue(r.answer().startsWith("Research notes"));
    }

    @Test
    void codingRequestRunsOnlyTheCoder() {
        Run r = run("Write a Java function to reverse a string", false);

        assertEquals(List.of("Coder"), doneOrder(r.events()));
        assertTrue(r.answer().contains("public class Hello"));
    }

    @Test
    void eachKindOfRequestGoesToItsOwnAgent() {
        assertEquals(List.of("Planner"), doneOrder(run("Make a plan to learn Spring Boot", false).events()));
        assertEquals(List.of("Summarizer"), doneOrder(run("Summarize this article for me", false).events()));
        assertEquals(List.of("Translator"), doneOrder(run("Translate good morning into Spanish", false).events()));
        assertEquals(List.of("Reviewer"), doneOrder(run("Review my essay introduction", false).events()));
    }

    @Test
    void userCanForceAnAgentInsteadOfAutoDetect() {
        Run r = run("Explain how microservices communicate", new MockProvider(), false, "planner");

        assertEquals(List.of("Planner"), doneOrder(r.events()));
        assertEquals("Planner agent: Agent chosen by the user", r.events().get(0).detail());
    }

    @Test
    void unknownForcedAgentIsRejected() {
        Orchestrator o = new Orchestrator(new AgentFactory(new MockProvider()), new EventBus());
        assertThrows(IllegalArgumentException.class, () -> o.route("hello", "wizard"));
    }

    @Test
    void reviewOfCodeApprovesWithoutLoopingWhenTheCodeIsFine() {
        Run r = run("Write a Java function to reverse a string", true);

        assertEquals(List.of("Coder", "Reviewer"), doneOrder(r.events()));
        assertEquals(0, count(r.events(), "REJECTED"));
        assertTrue(r.answer().contains("public class Hello"));   // the code, not the verdict
    }

    @Test
    void strictReviewerSendsTheCodeBackToTheCoderOnce() {
        Run r = run("Write a Java function to reverse a string (strict)", true);

        assertEquals(1, count(r.events(), "REJECTED"));
        assertEquals(List.of("Coder", "Reviewer", "Coder", "Reviewer"), doneOrder(r.events()));
        assertTrue(r.answer().contains("REVISED"));              // answer is the revised code
    }

    @Test
    void reviewLoopStopsAtMaxRounds() {
        LLMClient alwaysRejects = req -> new LLMResponse(
                req.systemPrompt().contains("reviewer") ? "REJECTED: not good" : "some code", 1, 1);

        Run r = run("Write a Java function", alwaysRejects, true, null);

        assertEquals(3, count(r.events(), "REJECTED"));          // 2 sent back + 1 "limit reached" note
        assertEquals("some code", r.answer());
    }

    @Test
    void reviewOptionIsIgnoredForNonCodingRequests() {
        Run r = run("Explain how microservices communicate", true);
        assertEquals(List.of("Researcher"), doneOrder(r.events()));
    }

    @Test
    void commandQueueLogsTheTaskAndCanReplayIt() {
        Run r = run("Explain how microservices communicate", false);
        TaskQueue q = r.orchestrator().queue();

        assertEquals(1, q.log().size());
        assertEquals(0, q.pendingCount());
        assertEquals("Researcher", q.replay().get(0).agentName());
    }

    @Test
    void aTwoStepRequestRunsExactlyTheTwoAgentsItNeedsInOrder() {
        List<AgentEvent> events = new ArrayList<>();
        EventBus bus = new EventBus();
        bus.subscribe(events::add);
        Orchestrator o = new Orchestrator(new AgentFactory(new MockProvider()), bus, new KeywordRouter(), 2, false);

        String answer = o.run("Research solar panels, then write a Python function for them",
                o.plan("Research solar panels, then write a Python function for them", null));

        assertEquals(List.of("Researcher", "Coder"), doneOrder(events));      // no planner, reviewer or summarizer
        assertTrue(events.get(0).detail().startsWith("Researcher, then Coder agents"));
        assertTrue(answer.contains("## Researcher") && answer.contains("## Coder"));
    }

    @Test
    void aForcedAgentIsNeverSplitIntoSteps() {
        Orchestrator o = new Orchestrator(new AgentFactory(new MockProvider()), new EventBus(), new KeywordRouter(), 2, false);
        assertEquals(1, o.plan("Research solar panels, then write code", "researcher").size());
    }
}
