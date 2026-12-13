import { useCallback, useEffect, useState } from "react";
import { api } from "./api";
import type { Health, ProviderInfo, RunDetail, RunSummary, StartOptions } from "./types";
import GoalForm from "./components/GoalForm";
import Logo from "./components/Logo";
import AgentPanel from "./components/AgentPanel";
import LiveFeed from "./components/LiveFeed";
import RunHistory from "./components/RunHistory";
import AnswerPanel from "./components/AnswerPanel";
import UsagePanel from "./components/UsagePanel";
import { statusLabel } from "./format";

export default function App() {
  const [health, setHealth] = useState<Health | null>(null);
  const [backendDown, setBackendDown] = useState(false);
  const [providers, setProviders] = useState<ProviderInfo[]>([]);
  const [runs, setRuns] = useState<RunSummary[]>([]);
  const [activeId, setActiveId] = useState<number | null>(null);
  const [active, setActive] = useState<RunDetail | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [draft, setDraft] = useState<{ n: number; runId: number; goal: string; documentName?: string | null; imageCount: number } | null>(null);

  const refreshRuns = useCallback(() => {
    api.listRuns().then(setRuns).catch(() => {});
  }, []);

  // On load: check the backend, load providers and history
  useEffect(() => {
    api.health().then((h) => { setHealth(h); setBackendDown(false); })
      .catch(() => setBackendDown(true));
    api.providers().then(setProviders).catch(() => {});
    refreshRuns();
  }, [refreshRuns]);

  // Live feed: the server PUSHES updates over server-sent events (no polling).
  // If the stream cannot be opened, fall back to polling every 700 ms.
  useEffect(() => {
    if (activeId === null) return;
    let stop = false;
    let timer = 0;
    let source: EventSource | null = null;

    const poll = async () => {
      try {
        const detail = await api.getRun(activeId);
        if (stop) return;
        setActive(detail);
        if (detail.status !== "RUNNING") { refreshRuns(); return; }
      } catch (e) {
        if (!stop) setError(String(e));
        return;
      }
      if (!stop) timer = window.setTimeout(poll, 700);
    };

    if (typeof EventSource === "undefined") {
      poll();
    } else {
      source = new EventSource(api.streamUrl(activeId));
      source.addEventListener("update", (e) => {
        if (!stop) setActive(JSON.parse((e as MessageEvent).data) as RunDetail);
      });
      source.addEventListener("end", () => { source?.close(); refreshRuns(); });
      source.onerror = () => {            // stream failed or the server closed it: finish by polling
        source?.close();
        source = null;
        if (!stop) poll();
      };
    }
    return () => { stop = true; window.clearTimeout(timer); source?.close(); };
  }, [activeId, refreshRuns]);

  const begin = async (start: () => Promise<{ id: number }>) => {
    setError(null);
    try {
      const { id } = await start();
      setActive(null);
      setActiveId(id);
      refreshRuns();
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    }
  };

  const startRun = (options: StartOptions) => begin(() => api.startRun(options));

  const cancel = async (id: number) => {
    setError(null);
    try { await api.cancel(id); } catch (e) { setError(e instanceof Error ? e.message : String(e)); }
  };

  const remove = async (id: number) => {
    const goal = runs.find((r) => r.id === id)?.goal ?? "";
    const short = goal.length > 80 ? goal.slice(0, 80) + "..." : goal;
    const what = short ? `the request "${short}"` : "this request";
    if (!window.confirm(`Delete ${what} from your history?\n\nIts answer, activity log and any attached PDF will be removed. This cannot be undone.`)) return;
    setError(null);
    try {
      await api.deleteRun(id);
      if (id === activeId) { setActiveId(null); setActive(null); }
      refreshRuns();
    } catch (e) { setError(e instanceof Error ? e.message : String(e)); }
  };

  /** Puts an earlier prompt (and its attachments) back into the request box so it can be changed and run again. */
  const editAndRun = (r: RunDetail) => {
    setDraft({ n: Date.now(), runId: r.id, goal: r.goal, documentName: r.documentName, imageCount: r.imageCount ?? 0 });
    window.scrollTo({ top: 0, behavior: "smooth" });
  };

  const replay = (id: number) => begin(() => api.replay(id));

  const running = active?.status === "RUNNING";
  const [copied, setCopied] = useState(false);
  const copyAnswer = async () => {
    if (!active?.finalAnswer) return;
    try { await navigator.clipboard.writeText(active.finalAnswer); setCopied(true); window.setTimeout(() => setCopied(false), 1500); }
    catch { /* clipboard not available */ }
  };

  return (
    <div className="app">
      <header className="topbar">
        <div className="brand">
          <span className="logo"><Logo size={30} /></span>
          <div>
            <h1>Conductor</h1>
            <p className="tag">A multi-agent layer on top of Claude and OpenAI models</p>
          </div>
        </div>
        <div className="badges">
          {backendDown && <span className="badge bad">Backend offline</span>}
          {health && health.storage !== "mysql" && (
            <span className="badge warn">In-memory only (MySQL not connected)</span>
          )}
        </div>
      </header>

      {backendDown && (
        <p className="banner error" role="alert">
          <span>Cannot reach the backend on port 8080. Start it with <code>mvn spring-boot:run</code>, then refresh this page.</span>
        </p>
      )}

      <div className="layout">
        <main>
          <section className="panel">
            <GoalForm onSubmit={startRun} busy={running} disabled={running || backendDown} providers={providers} draft={draft} />
            {error && (
              <p className="banner error" role="alert">
                <span>{error}</span>
                <button type="button" className="icon-btn" aria-label="Dismiss" onClick={() => setError(null)}>✕</button>
              </p>
            )}
          </section>

          {!active && (
            <section className="panel empty">
              <h2>How it works</h2>
              <ol className="how">
                <li><strong>Describe</strong> what you need in plain words.</li>
                <li><strong>Conductor routes it</strong> to the one agent that fits: research, code, a plan, a summary, a translation or a review.</li>
                <li><strong>Watch it work</strong> live, then read the answer and the token and cost report.</li>
              </ol>
            </section>
          )}

          {active && (
            <>
              <section className="panel">
                <div className="panel-head">
                  <h2 className="run-title">
                    <span className="run-goal">{active.goal}</span>
                    {active.status !== "COMPLETED" && (
                      <span className={"status " + active.status}>
                        {running && <span className="spinner" aria-hidden="true" />}
                        {statusLabel(active.status)}
                      </span>
                    )}
                  </h2>
                  <div className="actions">
                    {running && <button className="btn danger" onClick={() => cancel(active.id)}>Cancel run</button>}
                    <button className="btn" disabled={running} onClick={() => replay(active.id)}>Run again</button>
                    <button className="btn" disabled={running} onClick={() => editAndRun(active)}>Edit and run</button>
                  </div>
                </div>
                {(active.documentName || (active.imageCount ?? 0) > 0) && (
                  <p className="attached">
                    Attached: {[active.documentName, (active.imageCount ?? 0) > 0 ? `${active.imageCount} image${active.imageCount === 1 ? "" : "s"}` : null].filter(Boolean).join(" · ")}
                  </p>
                )}
                <AgentPanel events={active.events} />
              </section>

              {active.finalAnswer && (
                <section className="panel answer">
                  <div className="panel-head">
                    <h2>Answer</h2>
                    <button className="btn" onClick={copyAnswer}>{copied ? "Copied" : "Copy"}</button>
                  </div>
                  <AnswerPanel answer={active.finalAnswer} events={active.events} />
                </section>
              )}

              {active.status !== "RUNNING" && (
                <section className="panel">
                  <h2>Token and cost report</h2>
                  <UsagePanel usage={active.usage} perAgent={active.perAgent} events={active.events} defaultProvider={active.provider} />
                </section>
              )}

              <section className="panel">
                <details open={running}>
                  <summary><h2 className="inline">Live event feed <span className="count">{active.events.length}</span></h2></summary>
                  <LiveFeed events={active.events} />
                </details>
              </section>
            </>
          )}
        </main>

        <aside className="panel history-panel">
          <h2>Run History</h2>
          <RunHistory runs={runs} activeId={activeId} onSelect={setActiveId} onDelete={remove} />
        </aside>
      </div>
    </div>
  );
}
