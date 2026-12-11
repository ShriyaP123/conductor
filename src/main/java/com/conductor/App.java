package com.conductor;

import com.conductor.agent.AgentFactory;
import com.conductor.core.Orchestrator;
import com.conductor.event.*;
import com.conductor.llm.*;

public class App {
    public static void main(String[] args) {
        String goal = args.length > 0 ? String.join(" ", args)
                : "Explain microservices and give a Java example";

        LLMClient client = new MockProvider();          // swap this line to change the AI
        EventBus bus = new EventBus();
        bus.subscribe(new ConsoleView());

        Orchestrator conductor = new Orchestrator(new AgentFactory(client), bus);
        System.out.println("GOAL: " + goal + "\n");
        conductor.run(goal);
    }
}
