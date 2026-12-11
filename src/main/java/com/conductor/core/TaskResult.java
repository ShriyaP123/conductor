package com.conductor.core;

/** What a finished command returns: which agent ran and what it produced. */
public record TaskResult(String agentName, String output) {}
