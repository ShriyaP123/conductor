import { useCallback, useEffect, useState } from "react";
import { api } from "./api";
import type { Health, ProviderInfo, RunDetail, RunSummary } from "./types";
import GoalForm from "./components/GoalForm";
import AgentPanel from "./components/AgentPanel";
import LiveFeed from "./components/LiveFeed";
import RunHistory from "./components/RunHistory";
import UsagePanel from "./components/UsagePanel";

// One example per kind of request, so the routing is easy to demonstrate
const EXAMPLE_GOALS = [
  "Compare SQL and NoSQL databases",
  "Write a Java function to reverse a string",
  "Make a plan to learn Spring Boot in 4 weeks",
  "Summarize: microservices split one big application into small services that talk over the network",
  "Translate good morning into Spanish",
];

export default function App() {
  const [health, setHealth] = useState<Health | null>(null);
  const [backendDown, setBackendDown] = useState(false);
  const [providers, setProviders] = useState<ProviderInfo[]>([]);
  const [runs, setRuns] = useState<RunSummary[]>([]);
  const [activeId, setActiveId] = useState<number | null>(null);
  const [active, setActive] = useState<RunDetail | null>(null);
  const [error, setError] = useState<string | null>(null);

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

  // Poll the selected run every 700 ms until it finishes (this is the "live feed")
  useEffect(() => {
    if (activeId === null) return;
    let stop = false;
    let timer = 0;
    const tick = async () => {
      try {
        const detail = await api.getRun(activeId);
        if (stop) return;
        setActive(detail);
        if (detail.status !== "RUNNING") { refreshRuns(); return; }
      } catch (e) {
        if (!stop) setError(String(e));
        return;
      }
      if (!stop) timer = window.setTimeout(tick, 700);
    };
    timer = window.setTimeout(tick, 0);
    return () => { stop = true; window.clearTimeout(timer); };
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

  const startRun = (goal: string, provider: string, agent: string, review: boolean) =>
    begin(() => api.startRun(goal, provider, agent, review));

  const replay = (id: number) => begin(() => api.replay(id));

  const running = active?.status === "RUNNING";

  return (
    <div className="layout">
      <header>
        <div>
          <h1>Conductor</h1>
          <p className="tag">Tell it what you need. The Conductor picks the right agent. · Group 6</p>
        </div>
        <div className="badges">
          {backendDown && <span className="badge bad">Backend offline</span>}
          {health && (
            <span className={"badge " + (health.storage === "mysql" ? "good" : "warn")}>
              Storage: {health.storage === "mysql" ? "MySQL" : "In-memory (MySQL not connected)"}
            </span>
          )}
        </div>
      </header>

      <main>
        <section className="panel">
          <GoalForm onSubmit={startRun} disabled={running || backendDown}
                    examples={EXAMPLE_GOALS} providers={providers} />
          {error && <p className="error">{error}</p>}
        </section>

        {active && (
          <>
            <section className="panel">
              <h2>
                Routing <span className={"status " + active.status}>{active.status}</span>
                <span className="badge">Provider: {active.provider}</span>
                <button className="link replay" disabled={running} onClick={() => replay(active.id)}>
                  Replay this goal
                </button>
              </h2>
              <p className="goal">Goal: {active.goal}</p>
              <AgentPanel events={active.events} />
            </section>

            <section className="panel">
              <h2>Live event feed</h2>
              <LiveFeed events={active.events} />
            </section>

            {active.finalAnswer && (
              <section className="panel answer">
                <h2>Final answer</h2>
                <p>{active.finalAnswer}</p>
              </section>
            )}

            {active.status !== "RUNNING" && (
              <section className="panel">
                <h2>Token and cost report</h2>
                <UsagePanel usage={active.usage} provider={active.provider} />
              </section>
            )}
          </>
        )}
      </main>

      <aside className="panel">
        <h2>Run history</h2>
        <RunHistory runs={runs} activeId={activeId} onSelect={setActiveId} />
      </aside>
    </div>
  );
}
