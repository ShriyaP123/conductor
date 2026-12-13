package com.conductor.llm;

/** Thrown when the user cancels a run; the run ends with status CANCELLED. */
public class RunCancelledException extends RuntimeException {
    public RunCancelledException() { super("Run cancelled by the user"); }
}
