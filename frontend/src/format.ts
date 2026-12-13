import type { AgentEvent, RunStatus } from "./types";

/** Plain-language names for the status codes the backend sends. */
const STATUS_LABEL: Record<string, string> = {
  RUNNING: "Working",
  COMPLETED: "Done",
  FAILED: "Failed",
  CANCELLED: "Cancelled",
  STOPPED: "Stopped (limit reached)",
};

export const statusLabel = (s: RunStatus | string) => STATUS_LABEL[s] ?? s;

/** "just now", "5 min ago", "2 h ago", or a date for older runs. */
export function timeAgo(iso: string): string {
  const secs = Math.max(0, Math.round((Date.now() - new Date(iso).getTime()) / 1000));
  if (secs < 45) return "just now";
  if (secs < 3600) return `${Math.round(secs / 60)} min ago`;
  if (secs < 86400) return `${Math.round(secs / 3600)} h ago`;
  return new Date(iso).toLocaleDateString();
}

export function money(v: number): string {
  if (v === 0) return "$0.00";
  return v < 0.01 ? "$" + v.toFixed(6) : "$" + v.toFixed(4);
}

const PROVIDER_NAME: Record<string, string> = { claude: "Claude", openai: "OpenAI" };
export const providerName = (p: string) => PROVIDER_NAME[p] ?? p;

export interface Assignment { provider: string; model: string }

/** Which provider and model each agent used. The backend sends one ASSIGNED event per agent ("openai|gpt-4o-mini"). */
export function assignments(events: AgentEvent[]): Record<string, Assignment> {
  const out: Record<string, Assignment> = {};
  for (const e of events) {
    if (e.status !== "ASSIGNED") continue;
    const [provider, model] = e.detail.split("|");
    out[e.agentName.toLowerCase()] = { provider, model: model ?? "" };
  }
  return out;
}

export const assignmentText = (a?: Assignment) => (a ? `${providerName(a.provider)}${a.model ? " · " + a.model : ""}` : "");

/** A run's "agent" field looks like "summarizer:openai+coder:claude" (older runs: "summarizer"). */
export function stepsOf(agent: string): { agent: string; provider?: string }[] {
  if (!agent) return [];
  return agent.split("+").map((s) => {
    const [a, p] = s.split(":");
    return { agent: a, provider: p };
  });
}
