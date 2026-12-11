package com.conductor.llm;

import static org.junit.jupiter.api.Assertions.*;

import com.conductor.agent.Agent;
import com.conductor.agent.AgentFactory;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Factory pattern: objects are created by name, with the right decorator stack. */
class FactoryTest {
    private LLMClientFactory factory(String claudeKey) {
        return new LLMClientFactory(new LLMClientFactory.Settings(
                claudeKey, "claude-haiku-4-5", "http://localhost:1/", new Pricing(1, 5),
                "", "gpt-4o-mini", "http://localhost:1/", new Pricing(0.15, 0.6),
                0, 2, 3, 0));
    }

    @Test
    void agentFactoryCreatesEveryAgentByName() {
        AgentFactory f = new AgentFactory(new MockProvider());
        for (String type : List.of("planner", "researcher", "coder", "reviewer", "summarizer", "translator")) {
            Agent a = f.create(type);
            assertEquals(type, a.name().toLowerCase());
        }
        assertThrows(IllegalArgumentException.class, () -> f.create("nobody"));
    }

    @Test
    void providersWithoutKeysAreReportedUnavailable() {
        LLMClientFactory f = factory("");
        assertTrue(f.isAvailable("mock"));
        assertTrue(f.isAvailable("flaky"));
        assertFalse(f.isAvailable("claude"));
        assertFalse(f.isAvailable("openai"));
        assertThrows(IllegalArgumentException.class, () -> f.create("claude", m -> {}));
    }

    @Test
    void flakyProviderRecoversThroughTheDecoratorStack() {
        List<String> retries = new ArrayList<>();
        ClientStack stack = factory("").create("flaky", retries::add);

        stack.client().complete(new LLMRequest("You are a planner.", "Goal: x"));

        assertEquals(2, retries.size());
        assertEquals(2, stack.usage().get().retries());
    }

    @Test
    void secondRunOfSameRequestIsServedFromSharedCache() {
        LLMClientFactory f = factory("");
        LLMRequest req = new LLMRequest("You are a planner.", "Goal: cache me");

        ClientStack run1 = f.create("mock", m -> {});
        run1.client().complete(req);
        ClientStack run2 = f.create("mock", m -> {});
        run2.client().complete(req);

        assertEquals(0, run1.usage().get().cacheHits());
        assertEquals(1, run2.usage().get().cacheHits());
        assertEquals(0, run2.usage().get().outputTokens());
    }

    @Test
    void realProviderBecomesAvailableWhenKeyIsSet() {
        assertTrue(factory("sk-test").isAvailable("claude"));
    }
}
