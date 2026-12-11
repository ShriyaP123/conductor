package com.conductor.event;

/** PATTERN: Observer. Anyone who wants live updates implements this. */
public interface EventListener {
    void onEvent(AgentEvent event);
}
