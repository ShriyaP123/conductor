import { useState } from "react";
import { AGENTS } from "../types";
import type { ProviderInfo } from "../types";

interface Props {
  onSubmit: (goal: string, provider: string, agent: string, review: boolean) => void;
  disabled: boolean;
  examples: string[];
  providers: ProviderInfo[];
}

export default function GoalForm({ onSubmit, disabled, examples, providers }: Props) {
  const [goal, setGoal] = useState(examples[0]);
  const [provider, setProvider] = useState("mock");
  const [agent, setAgent] = useState("auto");
  const [review, setReview] = useState(false);
  const [strict, setStrict] = useState(false);

  const chosen = providers.find((p) => p.name === provider);
  const fallbackProviders: ProviderInfo[] = [{ name: "mock", label: "Mock (free, offline)", available: true, note: "" }];

  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        const text = goal.trim();
        if (!text) return;
        // "(strict)" makes the mock reviewer reject the first draft (demo of the review loop)
        onSubmit(review && strict ? `${text} (strict)` : text, provider, agent, review);
      }}
    >
      <label htmlFor="goal">What do you need?</label>
      <textarea id="goal" rows={2} value={goal} onChange={(e) => setGoal(e.target.value)} />

      <div className="options">
        <label className="opt">
          Agent{" "}
          <select value={agent} onChange={(e) => setAgent(e.target.value)}>
            <option value="auto">Auto-detect (recommended)</option>
            {AGENTS.map((a) => (
              <option key={a.type} value={a.type}>{a.label} - {a.does}</option>
            ))}
          </select>
        </label>
        <label className="opt">
          Provider{" "}
          <select value={provider} onChange={(e) => setProvider(e.target.value)}>
            {(providers.length ? providers : fallbackProviders).map((p) => (
              <option key={p.name} value={p.name} disabled={!p.available}>
                {p.label}{p.available ? "" : " - key missing"}
              </option>
            ))}
          </select>
        </label>
      </div>
      <div className="options">
        <label className="opt">
          <input type="checkbox" checked={review} onChange={(e) => setReview(e.target.checked)} />
          Reviewer checks the code (coding requests only)
        </label>
        <label className="opt">
          <input type="checkbox" checked={strict} disabled={!review} onChange={(e) => setStrict(e.target.checked)} />
          Strict reviewer (mock demo: rejects the first draft)
        </label>
      </div>
      {chosen?.note && <p className="muted note">{chosen.note}</p>}

      <div className="row">
        <button type="submit" disabled={disabled || !goal.trim()}>
          {disabled ? "Running..." : "Run"}
        </button>
        <span className="examples">
          Try:{" "}
          {examples.map((ex) => (
            <button type="button" key={ex} className="link" onClick={() => setGoal(ex)}>
              {ex.length > 38 ? ex.slice(0, 38) + "..." : ex}
            </button>
          ))}
        </span>
      </div>
    </form>
  );
}
