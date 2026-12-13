package com.conductor.llm;

/** Thrown when a run reaches its spending or token cap; the run ends with status STOPPED. */
public class BudgetExceededException extends RuntimeException {
    public BudgetExceededException(String message) { super(message); }
}
