import type { RunSummary } from "../types";

interface Props {
  runs: RunSummary[];
  activeId: number | null;
  onSelect: (id: number) => void;
}

export default function RunHistory({ runs, activeId, onSelect }: Props) {
  if (runs.length === 0) return <p className="muted">No runs yet.</p>;
  return (
    <ul className="history">
      {runs.map((r) => (
        <li key={r.id}>
          <button className={r.id === activeId ? "active" : ""} onClick={() => onSelect(r.id)}>
            <span className="hgoal">#{r.id} {r.goal}</span>
            <span>
              <span className={"status " + r.status}>{r.status}</span>{" "}
              {r.agent && <span className="badge agent">{r.agent}</span>}{" "}
              <span className="badge">{r.provider}</span>
              {r.costUsd > 0 && <span className="badge warn"> ${r.costUsd.toFixed(4)}</span>}
            </span>
            <small>{new Date(r.createdAt).toLocaleString()}</small>
          </button>
        </li>
      ))}
    </ul>
  );
}
