import type { RunSummary } from "../types";
import { providerName, statusLabel, stepsOf, timeAgo } from "../format";

interface Props {
  runs: RunSummary[];
  activeId: number | null;
  onSelect: (id: number) => void;
  onDelete: (id: number) => void;
}

/** The agents of a run, in order. */
const steps = (agent: string) => stepsOf(agent);

export default function RunHistory({ runs, activeId, onSelect, onDelete }: Props) {
  if (runs.length === 0) return <p className="muted">Your chats will appear here.</p>;
  return (
    <ul className="history">
      {runs.map((r) => (
        <li key={r.id} className={"hitem" + (r.id === activeId ? " active" : "")}>
          <button className="hmain" onClick={() => onSelect(r.id)} aria-current={r.id === activeId}>
            <span className="hgoal">{r.goal}</span>
            <span className="hmeta">
              <span className={"status " + r.status}>{statusLabel(r.status)}</span>
              {steps(r.agent).map((s, i) => (
                <span key={i} className="badge agent">
                  {i + 1}. {s.agent}{(s.provider ?? r.provider) ? " · " + providerName(s.provider ?? r.provider) : ""}
                </span>
              ))}
              {r.costUsd > 0 && <span className="badge warn">${r.costUsd.toFixed(4)}</span>}
              <span className="htime">#{r.id} · {timeAgo(r.createdAt)}</span>
            </span>
          </button>
          <button className="del" aria-label={`Delete run ${r.id}`}
                  title={r.status === "RUNNING" ? "Cancel the run before deleting it" : "Delete this run"}
                  disabled={r.status === "RUNNING"} onClick={() => onDelete(r.id)}>
            ✕
          </button>
        </li>
      ))}
    </ul>
  );
}
