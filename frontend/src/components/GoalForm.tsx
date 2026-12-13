import { useEffect, useRef, useState } from "react";
import { api } from "../api";
import { AGENTS } from "../types";
import Picker from "./Picker";
import type { PickerOption } from "./Picker";
import { MAX_IMAGES, prepareImage } from "../attachments";
import type { PickedImage } from "../attachments";
import type { ProviderInfo, StartOptions, UploadedDocument } from "../types";

interface Props {
  onSubmit: (options: StartOptions) => void;
  disabled: boolean;
  busy: boolean;       // a run is in progress
  providers: ProviderInfo[];
  /** An earlier prompt to edit: its text and which attachments it had (the attachments stay on the server). */
  draft: { n: number; runId: number; goal: string; documentName?: string | null; imageCount: number } | null;
}

export default function GoalForm({ onSubmit, disabled, busy, providers, draft }: Props) {
  const [goal, setGoal] = useState("");
  const [provider, setProvider] = useState("");
  const [agent, setAgent] = useState("auto");
  const [agentProviders, setAgentProviders] = useState<Record<string, string>>({});   // per-agent provider (optional)
  const [maxCost, setMaxCost] = useState("");
  const [maxTokens, setMaxTokens] = useState("");
  const [advOpen, setAdvOpen] = useState(false);
  const [carried, setCarried] = useState<{ runId: number; documentName: string | null; imageCount: number } | null>(null);
  const textBox = useRef<HTMLTextAreaElement>(null);

  // "Edit and run" on an earlier run: load its prompt and attachments into the box
  useEffect(() => {
    if (!draft) return;
    setGoal(draft.goal);
    setDoc(null);
    setImages([]);
    setDocError(null);
    setCarried(draft.documentName || draft.imageCount > 0
      ? { runId: draft.runId, documentName: draft.documentName ?? null, imageCount: draft.imageCount } : null);
    setTimeout(() => textBox.current?.focus(), 150);
  }, [draft]);
  const [doc, setDoc] = useState<UploadedDocument | null>(null);
  const [reading, setReading] = useState(false);
  const [docError, setDocError] = useState<string | null>(null);
  const fileInput = useRef<HTMLInputElement>(null);

  const [images, setImages] = useState<PickedImage[]>([]);
  const [dragging, setDragging] = useState(false);

  /** Adds PDFs and pictures from the file chooser, a paste, or a drop. */
  const attachFiles = async (files: File[]) => {
    setDocError(null);
    for (const file of files) {
      if (/\.pdf$/i.test(file.name) || file.type === "application/pdf") {
        setReading(true);
        try { setDoc(await api.extractPdf(file)); }
        catch (e) { setDocError(e instanceof Error ? e.message : "Could not read that PDF."); }
        finally { setReading(false); }
      } else if (file.type.startsWith("image/")) {
        if (images.length >= MAX_IMAGES) { setDocError("You can attach up to " + MAX_IMAGES + " images."); break; }
        try { const img = await prepareImage(file); setImages((cur) => [...cur, img].slice(0, MAX_IMAGES)); }
        catch (e) { setDocError(e instanceof Error ? e.message : "Could not read that image."); }
      } else {
        setDocError("Attach a PDF or an image (PNG, JPEG, GIF or WebP).");
      }
    }
    if (fileInput.current) fileInput.current.value = "";
  };

  const removeImage = (id: string) => setImages((cur) => cur.filter((i) => i.id !== id));

  // Start on the first provider that has an API key.
  useEffect(() => {
    if (provider) return;
    const first = providers.find((p) => p.available);
    if (first) setProvider(first.name);
  }, [providers, provider]);

  // Esc closes the Advanced options window
  useEffect(() => {
    if (!advOpen) return;
    const esc = (e: KeyboardEvent) => { if (e.key === "Escape") setAdvOpen(false); };
    document.addEventListener("keydown", esc);
    return () => document.removeEventListener("keydown", esc);
  }, [advOpen]);

  const providerList: ProviderInfo[] = providers;
  const chosen = providerList.find((p) => p.name === provider);

  // "Claude (claude-haiku-4-5)" -> name and model
  const split = (label: string) => { const m = label.match(/^(.*?)\s*\((.*)\)$/); return m ? { name: m[1], model: m[2] } : { name: label, model: "" }; };
  const providerOptions: PickerOption[] = providerList.map((p) => ({
    value: p.name, title: split(p.label).name, disabled: !p.available,
    description: p.available ? split(p.label).model : "No API key. Add one to secrets.properties.",
  }));
  const agentOptions: PickerOption[] = [
    { value: "auto", title: "Auto", description: "Conductor picks the right agent (recommended)" },
    ...AGENTS.map((a) => ({ value: a.type, title: a.label, description: a.does })),
  ];
  const agentLabel = agent === "auto" ? "Auto (recommended)" : (AGENTS.find((a) => a.type === agent)?.label ?? agent);
  const activeCount = Object.values(agentProviders).filter((p) => p).length + (Number(maxCost) > 0 ? 1 : 0) + (Number(maxTokens) > 0 ? 1 : 0);
  const resetAdvanced = () => { setAgentProviders({}); setMaxCost(""); setMaxTokens(""); };
  const providerLabel = chosen ? split(chosen.label).name + (split(chosen.label).model ? " · " + split(chosen.label).model : "") : "Loading...";
  const noProvider = providers.length > 0 && !providers.some((p) => p.available);
  const canSubmit = !disabled && !!provider && !reading && (goal.trim().length > 0 || !!doc || images.length > 0 || !!carried?.documentName || (carried?.imageCount ?? 0) > 0);

  const submit = () => {
    const text = goal.trim();
    if (!canSubmit) return;
    const overrides = Object.fromEntries(Object.entries(agentProviders).filter(([, p]) => p));
    onSubmit({
      goal: text,          // may be empty when something is attached: the backend then summarizes or describes it
      documentName: doc?.name, document: doc?.text,
      reuseFrom: carried ? carried.runId : undefined,
      reuseDocument: carried?.documentName ? true : undefined,
      reuseImages: carried && carried.imageCount > 0 ? true : undefined,
      images: images.length ? images.map((i) => ({ mediaType: i.mediaType, data: i.data })) : undefined,
      provider, agent, review: false,
      agentProviders: Object.keys(overrides).length ? overrides : undefined,
      maxCostUsd: Number(maxCost) > 0 ? Number(maxCost) : undefined,
      maxTokens: Number(maxTokens) > 0 ? Number(maxTokens) : undefined,
    });
  };

  return (
    <form className="goal-form" onSubmit={(e) => { e.preventDefault(); submit(); }}>
      <label htmlFor="goal" className="form-title">What do you need?</label>
      <div className={"composer" + (dragging ? " dragging" : "")}
           onDragOver={(e) => { e.preventDefault(); setDragging(true); }}
           onDragLeave={() => setDragging(false)}
           onDrop={(e) => { e.preventDefault(); setDragging(false); attachFiles(Array.from(e.dataTransfer.files)); }}>
        {(doc || reading || images.length > 0 || carried) && (
          <div className="attachments">
            {reading && <span className="file-chip"><span className="file-name">Reading PDF...</span></span>}
            {carried?.documentName && !doc && (
              <span className="file-chip">
                <span className="file-icon" aria-hidden="true">PDF</span>
                <span className="file-text">
                  <span className="file-name" title={carried.documentName}>{carried.documentName}</span>
                  <small>from the earlier run</small>
                </span>
                <button type="button" aria-label="Remove PDF" onClick={() => setCarried({ ...carried, documentName: null })}>×</button>
              </span>
            )}
            {carried && carried.imageCount > 0 && (
              <span className="file-chip">
                <span className="file-text">
                  <span className="file-name">{carried.imageCount} image{carried.imageCount === 1 ? "" : "s"}</span>
                  <small>from the earlier run</small>
                </span>
                <button type="button" aria-label="Remove images" onClick={() => setCarried({ ...carried, imageCount: 0 })}>×</button>
              </span>
            )}
            {doc && (
              <span className="file-chip">
                <span className="file-icon" aria-hidden="true">PDF</span>
                <span className="file-text">
                  <span className="file-name" title={doc.name}>{doc.name}</span>
                  <small>{doc.pages} page{doc.pages === 1 ? "" : "s"} · about {doc.approxTokens.toLocaleString()} tokens</small>
                </span>
                <button type="button" aria-label="Remove PDF" onClick={() => setDoc(null)}>×</button>
              </span>
            )}
            {images.map((img) => (
              <span key={img.id} className="thumb">
                <img src={img.preview} alt={img.name} />
                <button type="button" aria-label={"Remove " + img.name} onClick={() => removeImage(img.id)}>×</button>
              </span>
            ))}
          </div>
        )}
        <textarea
          ref={textBox}
          id="goal" rows={3} value={goal} maxLength={2000}
          placeholder={doc || images.length ? "Optional: say what to do with this, for example: Summarize it" : "For example: Write a Java function to reverse a string"}
          onChange={(e) => setGoal(e.target.value)}
          onPaste={(e) => {
            const files = Array.from(e.clipboardData.files).filter((f) => f.type.startsWith("image/"));
            if (files.length) { e.preventDefault(); attachFiles(files); }       // a pasted screenshot becomes an attachment
          }}
          onKeyDown={(e) => { if (e.key === "Enter" && (e.ctrlKey || e.metaKey)) { e.preventDefault(); submit(); } }}
        />
        <div className="composer-bar">
          <input ref={fileInput} type="file" accept="application/pdf,.pdf,image/png,image/jpeg,image/gif,image/webp" multiple hidden
                 onChange={(e) => attachFiles(Array.from(e.target.files ?? []))} />
          <button type="button" className="attach-btn" disabled={reading || disabled} onClick={() => fileInput.current?.click()}
                  aria-label="Attach a PDF or image">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
              <path d="M21.4 11.1l-9.2 9.2a6 6 0 0 1-8.5-8.5l9.2-9.2a4 4 0 0 1 5.7 5.7l-9.2 9.2a2 2 0 0 1-2.8-2.8l8.5-8.5" />
            </svg>
            Attach
          </button>
          <div className="composer-picks">
            <Picker label="Who should handle it?" shortLabel="Agent" help="Each agent is a specialist. Auto lets Conductor read your request and pick the right one, or you can choose one yourself." value={agent} options={agentOptions} buttonText={agentLabel} onChange={setAgent} />
            <Picker label="AI model" shortLabel="Model" help="Which AI company and model writes the answer. Each one bills your own API key." value={provider} options={providerOptions} buttonText={providerLabel} onChange={setProvider} />
          </div>
        </div>
      </div>
      {doc?.truncated && <p className="hint">This PDF is long, so only its first part will be used.</p>}
      {docError && <p className="banner error" role="alert">{docError}</p>}

      {noProvider && (
        <p className="banner error" role="alert">
          No AI provider is configured. Add a Claude or OpenAI API key to <code>secrets.properties</code>, restart the backend and refresh this page.
        </p>
      )}

      {advOpen && (
        <div className="modal-backdrop" onMouseDown={(e) => { if (e.target === e.currentTarget) setAdvOpen(false); }}>
          <div className="modal" role="dialog" aria-modal="true" aria-labelledby="adv-title">
            <div className="modal-head">
              <h2 id="adv-title">Advanced options</h2>
              <button type="button" className="modal-close" aria-label="Close" onClick={() => setAdvOpen(false)}>×</button>
            </div>
            <div className="modal-body">
              <section>
              <div className="adv-head">
                <h3>Model per agent</h3>
              </div>
              <p className="hint">By default every agent uses the model chosen above. Pick a different one for an agent, for example a cheaper model for translating.</p>
              <div className="adv-rows">
                {AGENTS.map((a) => (
                  <label key={a.type} className="adv-row">
                    <span className="adv-name">{a.label}</span>
                    <select value={agentProviders[a.type] ?? ""}
                            onChange={(e) => setAgentProviders({ ...agentProviders, [a.type]: e.target.value })}>
                      <option value="">Same as the model above</option>
                      {providerList.map((p) => (
                        <option key={p.name} value={p.name} disabled={!p.available}>{p.label}</option>
                      ))}
                    </select>
                  </label>
                ))}
              </div>
            </section>
            <section>
              <h3>Spending limit</h3>
              <p className="hint">The run stops safely, keeping the work already done, when either limit is reached. Leave empty for no limit.</p>
              <div className="adv-limits">
                <label className="adv-limit">
                  <span>Cost</span>
                  <span className="adv-input"><b>$</b>
                    <input type="number" inputMode="decimal" min="0" step="0.01" placeholder="No limit" value={maxCost}
                           onChange={(e) => setMaxCost(e.target.value)} />
                  </span>
                </label>
                <label className="adv-limit">
                  <span>Tokens</span>
                  <span className="adv-input">
                    <input type="number" inputMode="numeric" min="0" step="100" placeholder="No limit" value={maxTokens}
                           onChange={(e) => setMaxTokens(e.target.value)} />
                  </span>
                </label>
              </div>
            </section>
            </div>
            <div className="modal-foot">
              <button type="button" className="btn reset-btn" disabled={activeCount === 0} onClick={resetAdvanced}>Reset all</button>
              <button type="button" className="primary" onClick={() => setAdvOpen(false)}>Done</button>
            </div>
          </div>
        </div>
      )}

      <div className="form-actions">
        <button type="submit" className="primary" disabled={!canSubmit}>
          {busy ? "Working..." : "Run"}
        </button>
        <span className="hint kbd">or press Ctrl + Enter</span>
        <button type="button" className="adv-toggle" aria-haspopup="dialog" onClick={() => setAdvOpen(true)}>
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" aria-hidden="true">
            <path d="M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12M20 18h0" /><circle cx="16" cy="6" r="2" /><circle cx="10" cy="12" r="2" /><circle cx="18" cy="18" r="2" />
          </svg>
          Advanced options
          {activeCount > 0 && <span className="adv-count">{activeCount}</span>}
        </button>
      </div>
    </form>
  );
}
