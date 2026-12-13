package com.conductor.llm;

import static org.junit.jupiter.api.Assertions.*;

import com.conductor.agent.Agent;
import com.conductor.agent.AgentFactory;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Factory pattern: objects are created by name, with the right decorator stack. */
class FactoryTest {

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
        try (StubClaudeServer stub = new StubClaudeServer()) {
            LLMClientFactory f = stub.factory("", "");
            assertFalse(f.isAvailable("claude"));
            assertFalse(f.isAvailable("openai"));
            assertFalse(f.isAvailable("mock"));            // there is no built-in fake provider any more
            assertTrue(f.defaultProvider().isEmpty());
            assertThrows(IllegalArgumentException.class, () -> f.create("claude", m -> {}));
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> f.create(null, m -> {}));
            assertTrue(e.getMessage().contains("No AI provider is configured"));
        }
    }

    @Test
    void theDefaultProviderIsTheFirstOneThatHasAKey() {
        try (StubClaudeServer stub = new StubClaudeServer()) {
            assertEquals("claude", stub.factory("sk-test", "sk-oa").defaultProvider().orElseThrow());
            assertEquals("openai", stub.factory("", "sk-oa").defaultProvider().orElseThrow());
        }
    }

    @Test
    void secondRunOfSameRequestIsServedFromSharedCache() {
        try (StubClaudeServer stub = new StubClaudeServer()) {
            LLMClientFactory f = stub.factory("sk-test", "");
            LLMRequest req = new LLMRequest("You are a planner.", "Goal: cache me");

            ClientStack run1 = f.create("claude", m -> {});
            run1.client().complete(req);
            ClientStack run2 = f.create("claude", m -> {});
            run2.client().complete(req);

            assertEquals(0, run1.usage().get().cacheHits());
            assertEquals(30, run1.usage().get().inputTokens());
            assertEquals(1, run2.usage().get().cacheHits());
            assertEquals(0, run2.usage().get().outputTokens());
            assertEquals(1, stub.requests.get());           // the second run never reached the (paid) API
        }
    }

    @Test
    void realProviderBecomesAvailableWhenKeyIsSet() {
        try (StubClaudeServer stub = new StubClaudeServer()) {
            assertTrue(stub.factory("sk-test", "").isAvailable("claude"));
        }
    }
}
