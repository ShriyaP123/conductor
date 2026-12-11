package com.conductor.event;

/** A message describing something that happened, e.g. "Coder started". */
public record AgentEvent(String agentName, String status, String detail) {}
