package com.conductor.llm.decorator;

import com.conductor.llm.BudgetExceededException;
import com.conductor.llm.LLMClient;
import com.conductor.llm.LLMRequest;
import com.conductor.llm.LLMResponse;
import com.conductor.llm.RunCancelledException;
import com.conductor.llm.RunControl;
import com.conductor.llm.Usage;
import java.util.function.Supplier;

/**
 * Decorator: stops a run before an AI call when the run was cancelled or its budget is used up.
 * The budget is shared by all agents of the run (it reads the run's TOTAL usage).
 * A cap of 0 means "no limit".
 */
public class BudgetLimitClient extends LLMClientDecorator {
    private final RunControl control;
    private final Supplier<Usage> runTotal;
    private final double maxCostUsd;
    private final int maxTokens;

    public BudgetLimitClient(LLMClient inner, RunControl control, Supplier<Usage> runTotal,
                             double maxCostUsd, int maxTokens) {
        super(inner);
        this.control = control;
        this.runTotal = runTotal;
        this.maxCostUsd = maxCostUsd;
        this.maxTokens = maxTokens;
    }

    @Override
    public LLMResponse complete(LLMRequest request) {
        if (control != null && control.isCancelled()) throw new RunCancelledException();
        Usage used = runTotal.get();
        if (maxCostUsd > 0 && used.costUsd() >= maxCostUsd) {
            throw new BudgetExceededException(String.format(
                    "Budget of $%.4f reached (spent $%.4f); run stopped", maxCostUsd, used.costUsd()));
        }
        if (maxTokens > 0 && used.inputTokens() + used.outputTokens() >= maxTokens) {
            throw new BudgetExceededException("Token limit of " + maxTokens + " reached ("
                    + (used.inputTokens() + used.outputTokens()) + " used); run stopped");
        }
        return inner.complete(request);
    }
}
