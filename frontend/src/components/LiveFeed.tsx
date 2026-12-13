import type { AgentEvent } from "../types";
import { assignmentText, assignments } from "../format";

const PILL_TEXT: Record<string, string> = {
  ROUTED: "Chosen", START: "Started", DONE: "Finished", REJECTED: "Sent back",
  RETRY: "Retry", FAILED: "Failed", CANCELLED: "Cancelled", STOPPED: "Stopped",
};

export default function LiveFeed({ events }: { events: AgentEvent[] }) {
  const provider = assignments(events);
  const shown = events.filter((e) => e.status !== "ASSIGNED");     // ASSIGNED only carries the provider of each agent
  if (shown.length === 0) return <p className="muted">Waiting for the first agent...</p>;
  return (
    <ol className="feed" aria-live="polite">
      {shown.map((e, i) => {
        const where = assignmentText(provider[e.agentName.toLowerCase()]);
        return (
          <li key={i}>
            <span className={"pill " + e.status}>{PILL_TEXT[e.status] ?? e.status}</span>
            <span className="feed-who">
              <strong className="feed-agent">{e.agentName}</strong>
              {where && <span className="ptag">{where}</span>}
            </span>
            <span className="detail">{e.status === "START" ? "working..." : e.detail}</span>
          </li>
        );
      })}
    </ol>
  );
}
