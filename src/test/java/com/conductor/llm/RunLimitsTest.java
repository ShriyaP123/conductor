package com.conductor.llm;

import static org.junit.jupiter.api.Assertions.*;

import com.conductor.agent.AgentFactory;
import com.conductor.llm.decorator.BudgetLimitClient;
import com.conductor.llm.decorator.TokenCountingClient;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Final-submission features: budget limit, cancel, per-agent provider and per-agent usage. */
class RunLimitsTest {
    private final LLMRequest req = new LLMRequest("You are a planner.", "Goal: test");

    private final StubClaudeServer stub = new StubClaudeServer();

    @AfterEach
    void stopStub() { stub.close(); }

    private LLMClientFactory factory() { return stub.factory("sk-test", ""); }

    @Test
    void budgetDecoratorStopsTheRunWhenTheCostCapIsReached() {
        LLMClient fixed = r -> new LLMResponse("ok", 1_000_000, 0);          // costs $1.00 per call at $1 / million
        TokenCountingClient counter = new TokenCountingClient(fixed, new Pricing(1.0, 5.0), () -> 0);
        BudgetLimitClient limited = new BudgetLimitClient(counter, new RunControl(), counter::usage, 1.50, 0);

        limited.complete(req);                    // spent $1.00, under the cap
        limited.complete(req);                    // spent $2.00, now over the cap
        BudgetExceededException e = assertThrows(BudgetExceededException.class, () -> limited.complete(req));
        assertTrue(e.getMessage().contains("Budget"));
        assertEquals(2, counter.usage().calls());  // the third call never reached the provider
    }

    @Test
    void tokenLimitAlsoStopsTheRun() {
        LLMClient fixed = r -> new LLMResponse("ok", 400, 100);
        TokenCountingClient counter = new TokenCountingClient(fixed, Pricing.FREE, () -> 0);
        BudgetLimitClient limited = new BudgetLimitClient(counter, new RunControl(), counter::usage, 0, 800);

        limited.complete(req);                    // 500 tokens
        limited.complete(req);                    // 1000 tokens
        assertThrows(BudgetExceededException.class, () -> limited.complete(req));
    }

    @Test
    void zeroMeansNoLimit() {
        LLMClient fixed = r -> new LLMResponse("ok", 1_000_000, 1_000_000);
        TokenCountingClient counter = new TokenCountingClient(fixed, new Pricing(1, 5), () -> 0);
        BudgetLimitClient limited = new BudgetLimitClient(counter, new RunControl(), counter::usage, 0, 0);
        for (int i = 0; i < 5; i++) limited.complete(req);
        assertEquals(5, counter.usage().calls());
    }

    @Test
    void cancelledRunMakesNoFurtherAiCalls() {
        RunControl control = new RunControl();
        RunClients run = factory().createRun("claude", Map.of(), 0, 0, control, m -> {});
        AgentFactory agents = new AgentFactory(run::client);

        agents.create("researcher").handle("Explain caching");
        control.cancel();
        assertThrows(RunCancelledException.class, () -> agents.create("coder").handle("Write code"));
        assertEquals(1, run.total().calls());
    }

    @Test
    void usageIsReportedPerAgentAndAddsUpToTheTotal() {
        RunClients run = factory().createRun("claude", Map.of(), 0, 0, new RunControl(), m -> {});
        AgentFactory agents = new AgentFactory(run::client);

        agents.create("researcher").handle("Explain caching");
        agents.create("coder").handle("Write code for caching");

        Map<String, Usage> perAgent = run.perAgent();
        assertEquals(2, perAgent.size());
        assertTrue(perAgent.containsKey("researcher") && perAgent.containsKey("coder"));
        int sum = perAgent.values().stream().mapToInt(u -> u.inputTokens() + u.outputTokens()).sum();
        assertEquals(run.total().inputTokens() + run.total().outputTokens(), sum);
        assertEquals(2, run.total().calls());
    }

    @Test
    void eachAgentCanUseItsOwnProvider() {
        // default provider is "claude" (the stub). The planner is sent to "openai", whose URL is unreachable, so every
        // call fails and RetryClient retries. The coder keeps using claude and is unaffected.
        LLMClientFactory both = stub.factory("sk-test", "sk-oa");
        RunClients run = both.createRun("claude", Map.of("planner", "openai"), 0, 0, new RunControl(), m -> {});
        AgentFactory agents = new AgentFactory(run::client);

        assertThrows(RuntimeException.class, () -> agents.create("planner").handle("Plan a trip"));
        agents.create("coder").handle("Write code");

        assertEquals(2, run.perAgent().get("planner").retries());     // 3 attempts = 2 retries, on the planner only
        assertEquals(0, run.perAgent().get("coder").retries());
        assertEquals(1, run.perAgent().get("coder").calls());
    }

    @Test
    void anUnavailableProviderForOneAgentIsRejected() {
        RunClients run = factory().createRun("claude", Map.of("coder", "openai"), 0, 0, new RunControl(), m -> {});
        assertThrows(IllegalArgumentException.class, () -> run.client("coder"));   // no OpenAI key configured
    }
}
