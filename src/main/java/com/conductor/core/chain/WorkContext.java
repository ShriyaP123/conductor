package com.conductor.core.chain;

/** The baton passed along the chain: the request, everything written so far, and the answer. */
public class WorkContext {
    private final String goal;
    private String work;
    private String lastOutput = "";
    private String answer = "";

    public WorkContext(String goal) { this.goal = goal; this.work = goal; }

    public String goal() { return goal; }
    public String work() { return work; }
    public String lastOutput() { return lastOutput; }
    /** The result the user actually receives (the reviewer's verdict is not the answer). */
    public String answer() { return answer; }

    /** Adds an agent's output; the next agent sees everything so far. */
    public void addOutput(String text, boolean isAnswer) {
        work = work + "\n" + text;
        lastOutput = text;
        if (isAnswer) answer = text;
    }

    /** Adds an instruction without treating it as an agent output. */
    public void addNote(String text) { work = work + "\n" + text; }
}
