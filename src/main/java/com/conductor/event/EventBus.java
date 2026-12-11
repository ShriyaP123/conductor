package com.conductor.event;

import java.util.ArrayList;
import java.util.List;

/**
 * PATTERN: Observer (the "subject" side).
 * Listeners subscribe; when something happens, publish() notifies all of them.
 * The orchestrator never needs to know who is listening (screen, log file, GUI...).
 */
public class EventBus {
    private final List<EventListener> listeners = new ArrayList<>();

    public void subscribe(EventListener l) { listeners.add(l); }

    public void publish(AgentEvent e) {
        for (EventListener l : listeners) l.onEvent(e);
    }
}
