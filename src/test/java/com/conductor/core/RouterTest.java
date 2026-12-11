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
}
