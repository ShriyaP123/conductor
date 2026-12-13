package com.conductor;

import com.conductor.agent.AgentFactory;
import com.conductor.core.Orchestrator;
import com.conductor.event.*;
import com.conductor.llm.*;

/**
 * Command-line mode (no UI, no database). Needs an API key in an environment variable:
 * ANTHROPIC_API_KEY (Claude) or OPENAI_API_KEY (OpenAI).
 */
public class App {
    public static void main(String[] args) {
        String goal = args.length > 0 ? String.join(" ", args)
                : "Explain microservices and give a Java example";

        LLMClient client = providerFromEnvironment();
        if (client == null) {
            System.err.println("No AI provider configured. Set ANTHROPIC_API_KEY or OPENAI_API_KEY, then run again.");
            System.exit(1);
        }
        EventBus bus = new EventBus();
        bus.subscribe(new ConsoleView());

        Orchestrator conductor = new Orchestrator(new AgentFactory(client), bus);
        System.out.println("GOAL: " + goal + "\n");
        conductor.run(goal);
    }

    private static LLMClient providerFromEnvironment() {
        String claude = System.getenv("ANTHROPIC_API_KEY");
        if (claude != null && !claude.isBlank()) return new ClaudeAdapter(claude, "claude-haiku-4-5", ClaudeAdapter.DEFAULT_URL);
        String openai = System.getenv("OPENAI_API_KEY");
        if (openai != null && !openai.isBlank()) return new OpenAIAdapter(openai, "gpt-4o-mini", OpenAIAdapter.DEFAULT_URL);
        return null;
    }
}
