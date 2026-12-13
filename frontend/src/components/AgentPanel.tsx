import Logo from "./Logo";
import { AGENTS } from "../types";
import type { AgentEvent } from "../types";
import { assignmentText, assignments } from "../format";

type State = "idle" | "working" | "done";

/** State comes from the LAST START/DONE event, so an agent re-run after a rejection shows "working" again. */
function stateOf(label: string, events: AgentEvent[]): State {
  const mine = events.filter((e) => e.agentName === label && (e.status === "START" || e.status === "DONE"));
  if (mine.length === 0) return "idle";
  return mine[mine.length - 1].status === "DONE" ? "done" : "working";
}

const STATE_TEXT: Record<State, string> = { idle: "waiting", working: "working...", done: "done" };

/** Shows the Conductor's routing decision, one numbered step per agent that works (with its provider), and the agents not needed. */
export default function AgentPanel({ events }: { events: AgentEvent[] }) {
  const routed = events.find((e) => e.status === "ROUTED");
  const rejections = events.filter((e) => e.status === "REJECTED" && e.detail.startsWith("Round")).length;
  const retries = events.filter((e) => e.status === "RETRY").length;
  const provider = assignments(events);

  // The agents this run uses, in order. Older runs have no ASSIGNED events, so use the agents that worked.
  let labels = events.filter((e) => e.status === "ASSIGNED").map((e) => e.agentName);
  if (labels.length === 0) {
    labels = events.filter((e) => e.status === "START" || e.status === "DONE").map((e) => e.agentName);
  }
  labels = labels.filter((l, i) => labels.indexOf(l) === i);
  const steps = labels.map((l) => AGENTS.find((a) => a.label === l)).filter((a) => !!a);
  const unused = AGENTS.filter((a) => !labels.includes(a.label));

  return (
    <>
      <p className="routed">
        <span className="routed-icon"><Logo size={20} /></span>
        <span>
          <strong>Conductor</strong> {routed ? <>chose: {routed.detail}</> : "is reading your request..."}
        </span>
      </p>
      {steps.length > 0 && (
        <ol className="steps" aria-label="Steps">
          {steps.map((a, i) => {
            const s = stateOf(a.label, events);
            const runs = events.filter((e) => e.agentName === a.label && e.status === "DONE").length;
            const where = assignmentText(provider[a.type]);
            return (
              <li key={a.type} className={"step " + s}>
                <span className="step-num" aria-hidden="true">{i + 1}</span>
                <span className="step-body">
                  <span className="agent-name">{a.label}</span>
                  {where && <span className="ptag">{where}</span>}
                </span>
                <span className="agent-state">{STATE_TEXT[s]}{runs > 1 ? ` (x${runs})` : ""}</span>
              </li>
            );
          })}
        </ol>
      )}
      {unused.length > 0 && steps.length > 0 && (
        <p className="unused">Not needed: {unused.map((a) => a.label).join(", ")}</p>
      )}
      {(rejections > 0 || retries > 0) && (
        <p className="notes">
          {rejections > 0 && <span className="pill REJECTED">Reviewer sent code back {rejections}x</span>}
          {retries > 0 && <span className="pill RETRY">Provider retried {retries}x</span>}
        </p>
      )}
    </>
  );
}
