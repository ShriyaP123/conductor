package com.conductor.llm;

/** Price in US dollars per one million tokens. Configurable because vendor prices change. */
public record Pricing(double inputPerMillion, double outputPerMillion) {
    public static final Pricing FREE = new Pricing(0, 0);

    public double cost(int inputTokens, int outputTokens) {
        return (inputTokens * inputPerMillion + outputTokens * outputPerMillion) / 1_000_000.0;
    }
}
