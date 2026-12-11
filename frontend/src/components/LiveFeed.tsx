import type { AgentEvent } from "../types";

export default function LiveFeed({ events }: { events: AgentEvent[] }) {
  if (events.length === 0) return <p className="muted">Waiting for the first agent...</p>;
  return (
    <ul className="feed">
      {events.map((e, i) => (
        <li key={i}>
          <span className={"pill " + e.status}>{e.status}</span>
          <strong>{e.agentName}</strong>
          <span className="detail">{e.status === "START" ? "working..." : e.detail}</span>
        </li>
      ))}
    </ul>
  );
}
