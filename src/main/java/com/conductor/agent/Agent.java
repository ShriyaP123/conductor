package com.conductor.agent;

/** An agent does one job: takes text in, gives text out. */
public interface Agent {
    String name();
    String handle(String input);
}
