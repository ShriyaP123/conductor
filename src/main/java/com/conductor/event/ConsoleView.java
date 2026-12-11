package com.conductor.event;

/** An Observer that prints the live feed to the terminal. */
public class ConsoleView implements EventListener {
    @Override
    public void onEvent(AgentEvent e) {
        System.out.printf("[%-10s] %-6s %s%n", e.agentName(), e.status(), e.detail());
    }
}
