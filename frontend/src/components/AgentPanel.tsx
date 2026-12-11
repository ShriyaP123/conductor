import { AGENTS } from "../types";
import type { AgentEvent } from "../types";

type State = "idle" | "working" | "done";

/** State comes from the LAST START/DONE event, so an agent re-run after a rejection shows "working" again. */
function stateOf(label: string, events: AgentEvent[]): State {
  const mine = events.filter((e) => e.agentName === label && (e.status === "START" || e.status === "DONE"));
  if (mine.length === 0) return "idle";
  return mine[mine.length - 1].status === "DONE" ? "done" : "working";
}

/** Shows the Conductor's routing decision and which agent(s) actually worked. Unused agents stay greyed out. */
export default function AgentPanel({ events }: { events: AgentEvent[] }) {
  const routed = events.find((e) => e.status === "ROUTED");
  const rejections = events.filter((e) => e.status === "REJECTED" && e.detail.startsWith("Round")).length;
  const retries = events.filter((e) => e.status === "RETRY").length;

  return (
    <>
      <p className="routed">
        <strong>Conductor</strong> {routed ? <>→ {routed.detail}</> : "is reading your request..."}
      </p>
      <div className="agent-grid">
        {AGENTS.map((a) => {
          const s = stateOf(a.label, events);
          const runs = events.filter((e) => e.agentName === a.label && e.status === "DONE").length;
          return (
            <div key={a.type} className={"step " + s}>
              <strong>{a.label}</strong>
              <small>
                {s === "done" ? "done" : s === "working" ? "working..." : "not needed"}
                {runs > 1 ? ` (x${runs})` : ""}
              </small>
            </div>
          );
        })}
      </div>
      {(rejections > 0 || retries > 0) && (
        <p className="notes">
          {rejections > 0 && <span className="pill REJECTED">Reviewer sent code back {rejections}x</span>}
          {retries > 0 && <span className="pill RETRY">Provider retried {retries}x</span>}
        </p>
      )}
    </>
  );
}
