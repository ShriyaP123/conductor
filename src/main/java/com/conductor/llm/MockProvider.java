package com.conductor.llm;

/**
 * A fake AI with canned answers. Works offline and costs nothing.
 * It is one concrete Strategy for LLMClient.
 *
 * Demo behaviour: if the goal contains the word "strict", the reviewer rejects the first draft,
 * which makes the Chain of Responsibility send the work back to the coder.
 */
public class MockProvider implements LLMClient {
    private final long delayMs;

    public MockProvider() { this(0); }

    /** @param delayMs simulated thinking time per call (lets a UI show live progress) */
    public MockProvider(long delayMs) { this.delayMs = delayMs; }

    @Override
    public LLMResponse complete(LLMRequest r) {
        if (delayMs > 0) {
            try { Thread.sleep(delayMs); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
        String role = r.systemPrompt().toLowerCase();
        String user = r.userPrompt();
        String userLower = user.toLowerCase();
        String goal = user.lines().findFirst().orElse("").trim();
        String text;
        if (role.contains("translator")) {
            text = "RESPUESTA FINAL para \"" + goal + "\": el tema explicado de forma sencilla, con un ejemplo de codigo.";
        } else if (role.contains("planner")) {
            text = "Plan for \"" + goal + "\":\n1. Research the topic\n2. Write a code example\n3. Review the work\n4. Summarize";
        } else if (role.contains("researcher")) {
            text = "Research notes on \"" + goal + "\": the topic splits a big problem into small independent parts, "
                    + "each with one clear responsibility.";
        } else if (role.contains("coder")) {
            text = userLower.contains("please revise")
                    ? "// " + goal + "\npublic class Hello { public static void main(String[] a){ /* REVISED with error handling */ System.out.println(\"Hi\"); } }"
                    : "// " + goal + "\npublic class Hello { public static void main(String[] a){ System.out.println(\"Hi\"); } }";
        } else if (role.contains("reviewer")) {
            boolean reject = userLower.contains("strict") && !user.contains("REVISED");
            text = reject ? "REJECTED: add error handling to the code example."
                          : "APPROVED: the work looks correct.";
        } else if (role.contains("summarizer")) {
            text = "FINAL ANSWER for \"" + goal + "\": the topic explained simply, with a short working code example.";
        } else {
            text = "Mock response.";
        }
        int in = (r.systemPrompt().length() + user.length()) / 4;   // rough estimate: 4 chars per token
        int out = text.length() / 4;
        return new LLMResponse(text, in, out);
    }
}
