package com.conductor.core;

import static org.junit.jupiter.api.Assertions.*;

import com.conductor.core.router.KeywordRouter;
import com.conductor.core.router.LLMRouter;
import com.conductor.core.router.Route;
import com.conductor.core.router.TaskRouter;
import com.conductor.llm.LLMResponse;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Strategy pattern: two interchangeable routers decide which agent handles a request. */
class RouterTest {
    private final KeywordRouter keyword = new KeywordRouter();

    @Test
    void keywordRouterPicksTheRightAgent() {
        Map<String, String> expected = Map.ofEntries(
            Map.entry("Explain microservices", "researcher"),
            Map.entry("Compare SQL and NoSQL databases", "researcher"),
            Map.entry("What is the difference between TCP and UDP?", "researcher"),
            Map.entry("Explain microservices and give a Java example", "coder"),
            Map.entry("Write a Python script that renames files", "coder"),
            Map.entry("Debug this function", "coder"),
            Map.entry("Make a plan to learn Spring Boot in 4 weeks", "planner"),
            Map.entry("Give me a roadmap for becoming a data engineer", "planner"),
            Map.entry("Summarize the following paragraph", "summarizer"),
            Map.entry("TL;DR of this email please", "summarizer"),
            Map.entry("Translate hello into Spanish", "translator"),
            Map.entry("Review my cover letter", "reviewer"),
            Map.entry("Proofread this paragraph", "reviewer"));

        expected.forEach((request, agent) ->
                assertEquals(agent, keyword.route(request).agent(), "request: " + request));
    }

    @Test
    void wordsInsideOtherWordsDoNotTriggerARule() {
        // "plan" is inside "explanation" only as a suffix-free word start: must NOT match;
        // "class " is not inside "classic"
        assertEquals("researcher", keyword.route("Give an explanation of a classic idea").agent());
    }

    @Test
    void routeExplainsItsDecision() {
        Route r = keyword.route("Write a Java function");
        assertEquals("coder", r.agent());
        assertTrue(r.reason().contains("coding request"));
        assertEquals("Coder", r.agentDisplayName());
    }

    @Test
    void llmRouterUsesTheAnswerOfTheModel() {
        TaskRouter router = new LLMRouter(req -> new LLMResponse("planner", 5, 1), keyword);
        assertEquals("planner", router.route("Explain microservices").agent());   // overrides the keyword result
    }

    @Test
    void llmRouterFallsBackWhenTheModelReplyIsUseless() {
        TaskRouter router = new LLMRouter(req -> new LLMResponse("Mock response.", 5, 1), keyword);
        assertEquals("coder", router.route("Write a Java function").agent());
    }

    @Test
    void llmRouterFallsBackWhenTheCallFails() {
        TaskRouter router = new LLMRouter(req -> { throw new IllegalStateException("network down"); }, keyword);
        assertEquals("researcher", router.route("Explain microservices").agent());
    }

    // ---- Final submission: a request that clearly has several steps gets a short list of agents ----

    @Test
    void aRequestWithSeveralStepsReturnsOnlyTheAgentsItNeeds() {
        var routes = keyword.routeAll("Research how solar panels work, then write a Python function to model them");
        assertEquals(java.util.List.of("researcher", "coder"),
                routes.stream().map(Route::agent).toList());

        var three = keyword.routeAll("Make a plan for a web app, then write the code, and then summarize it");
        assertEquals(java.util.List.of("planner", "coder", "summarizer"),
                three.stream().map(Route::agent).toList());
    }

    @Test
    void aSingleStepRequestStillUsesExactlyOneAgent() {
        assertEquals(1, keyword.routeAll("Explain how solar panels work").size());
        assertEquals(1, keyword.routeAll("Write a Java class and then add a method").size());   // both steps are coding
        assertEquals("coder", keyword.routeAll("Write a Python script that renames files").get(0).agent());
    }

    @Test
    void multiStepRoutingIsCappedAtThreeAgents() {
        var routes = keyword.routeAll("Plan it, then write code, then review it, then summarize it, then translate it into French");
        assertTrue(routes.size() <= 3);
    }

    @Test
    void andSplitsTwoDifferentTasksButNotOneTask() {
        var two = keyword.routeAll("Summarize this pdf and write a java code for listing all verbs");
        assertEquals(java.util.List.of("summarizer", "coder"), two.stream().map(Route::agent).toList());
        assertTrue(two.get(1).task().startsWith("write a java code"));        // each step knows its own part

        assertEquals(1, keyword.routeAll("Compare SQL and NoSQL databases").size());
        assertEquals(1, keyword.routeAll("Translate hello and goodbye into Spanish").size());
        assertEquals(1, keyword.routeAll("Write code for sorting and searching").size());
    }
}
