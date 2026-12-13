import { useEffect, useRef, useState } from "react";
import { api } from "../api";
import { AGENTS } from "../types";
import type { ProviderInfo, StartOptions, UploadedDocument } from "../types";

interface Props {
  onSubmit: (options: StartOptions) => void;
  disabled: boolean;
  busy: boolean;       // a run is in progress
  providers: ProviderInfo[];
}

export default function GoalForm({ onSubmit, disabled, busy, providers }: Props) {
  const [goal, setGoal] = useState("");
  const [provider, setProvider] = useState("");
  const [agent, setAgent] = useState("auto");
  const [agentProviders, setAgentProviders] = useState<Record<string, string>>({});   // per-agent provider (optional)
  const [maxCost, setMaxCost] = useState("");
  const [maxTokens, setMaxTokens] = useState("");
  const [doc, setDoc] = useState<UploadedDocument | null>(null);
  const [reading, setReading] = useState(false);
  const [docError, setDocError] = useState<string | null>(null);
  const fileInput = useRef<HTMLInputElement>(null);

  const attach = async (file: File | undefined) => {
    if (!file) return;
    setDocError(null);
    if (!/\.pdf$/i.test(file.name)) { setDocError("Please choose a PDF file."); return; }
    setReading(true);
    try { setDoc(await api.extractPdf(file)); }
    catch (e) { setDoc(null); setDocError(e instanceof Error ? e.message : "Could not read that PDF."); }
    finally { setReading(false); if (fileInput.current) fileInput.current.value = ""; }
  };

  // Start on the first provider that has an API key.
  useEffect(() => {
    if (provider) return;
    const first = providers.find((p) => p.available);
    if (first) setProvider(first.name);
  }, [providers, provider]);

  const providerList: ProviderInfo[] = providers;
  const chosen = providerList.find((p) => p.name === provider);
  const noProvider = providers.length > 0 && !providers.some((p) => p.available);
  const canSubmit = !disabled && !!provider && !reading && (goal.trim().length > 0 || !!doc);

  const submit = () => {
    const text = goal.trim();
    if (!canSubmit) return;
    const overrides = Object.fromEntries(Object.entries(agentProviders).filter(([, p]) => p));
    onSubmit({
      goal: text || "Summarize this document.",
      documentName: doc?.name, document: doc?.text,
      provider, agent, review: false,
      agentProviders: Object.keys(overrides).length ? overrides : undefined,
      maxCostUsd: Number(maxCost) > 0 ? Number(maxCost) : undefined,
      maxTokens: Number(maxTokens) > 0 ? Number(maxTokens) : undefined,
    });
  };

  return (
    <form className="goal-form" onSubmit={(e) => { e.preventDefault(); submit(); }}>
      <label htmlFor="goal" className="form-title">What do you need?</label>
      <textarea
        id="goal" rows={3} value={goal} maxLength={2000}
        placeholder={doc ? "What should I do with the PDF? (leave empty to summarize it)" : "For example: Write a Java function to reverse a string"}
        onChange={(e) => setGoal(e.target.value)}
        onKeyDown={(e) => { if (e.key === "Enter" && (e.ctrlKey || e.metaKey)) { e.preventDefault(); submit(); } }}
      />

      <div className="attach">
        <input ref={fileInput} type="file" accept="application/pdf,.pdf" hidden
               onChange={(e) => attach(e.target.files?.[0])} />
        {!doc && (
          <button type="button" className="attach-btn" disabled={reading || disabled} onClick={() => fileInput.current?.click()}>
            {reading ? "Reading PDF..." : "Attach a PDF"}
          </button>
        )}
        {doc && (
          <span className="file-chip">
            <span className="file-name" title={doc.name}>{doc.name}</span>
            <small>{doc.pages} page{doc.pages === 1 ? "" : "s"}, about {doc.approxTokens.toLocaleString()} tokens</small>
            <button type="button" aria-label="Remove PDF" onClick={() => setDoc(null)}>×</button>
          </span>
        )}
        {!doc && !reading && <span className="hint">To summarize it or ask questions about it.</span>}
      </div>
      {doc?.truncated && <p className="hint">This PDF is long, so only its first part will be used.</p>}
      {docError && <p className="banner error" role="alert">{docError}</p>}

      <div className="fields">
        <label className="field">
          <span>Who should handle it?</span>
          <select value={agent} onChange={(e) => setAgent(e.target.value)}>
            <option value="auto">Let Conductor decide (recommended)</option>
            {AGENTS.map((a) => (
              <option key={a.type} value={a.type}>{a.label}: {a.does}</option>
            ))}
          </select>
        </label>
        <label className="field">
          <span>AI provider</span>
          <select value={provider} onChange={(e) => setProvider(e.target.value)}>
            {providerList.length === 0 && <option value="">Loading...</option>}
            {providerList.map((p) => (
              <option key={p.name} value={p.name} disabled={!p.available}>
                {p.label}{p.available ? "" : " (no API key)"}
              </option>
            ))}
          </select>
        </label>
      </div>
      {noProvider && (
        <p className="banner error" role="alert">
          No AI provider is configured. Add a Claude or OpenAI API key to <code>secrets.properties</code>, restart the backend and refresh this page.
        </p>
      )}
      {chosen?.note && <p className="hint">{chosen.note}</p>}

      <details className="advanced">
        <summary>Advanced: a provider per agent, and a budget</summary>
        <p className="hint">
          Use a cheap provider for simple agents and a stronger one for others. A request like
          "research X, then write the code" runs only those two agents, in that order.
        </p>
        <div className="agent-providers">
          {AGENTS.map((a) => (
            <label key={a.type} className="field">
              <span>{a.label}</span>
              <select value={agentProviders[a.type] ?? ""}
                      onChange={(e) => setAgentProviders({ ...agentProviders, [a.type]: e.target.value })}>
                <option value="">Same as above</option>
                {providerList.map((p) => (
                  <option key={p.name} value={p.name} disabled={!p.available}>{p.label}</option>
                ))}
              </select>
            </label>
          ))}
        </div>
        <div className="fields">
          <label className="field">
            <span>Stop if cost reaches (USD)</span>
            <input type="number" inputMode="decimal" min="0" step="0.01" placeholder="no limit" value={maxCost}
                   onChange={(e) => setMaxCost(e.target.value)} />
          </label>
          <label className="field">
            <span>Stop if tokens reach</span>
            <input type="number" inputMode="numeric" min="0" step="100" placeholder="no limit" value={maxTokens}
                   onChange={(e) => setMaxTokens(e.target.value)} />
          </label>
        </div>
      </details>

      <div className="form-actions">
        <button type="submit" className="primary" disabled={!canSubmit}>
          {busy ? "Working..." : "Run"}
        </button>
        <span className="hint kbd">or press Ctrl + Enter</span>
      </div>
    </form>
  );
}
