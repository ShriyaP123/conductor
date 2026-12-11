// These mirror the Java records in com.conductor.persistence.Models and com.conductor.llm.Usage

export type RunStatus = "RUNNING" | "COMPLETED" | "FAILED";

export interface RunSummary {
  id: number;
  goal: string;
  provider: string;
  agent: string; // the agent the Conductor routed this request to ("" until routed)
  status: RunStatus;
  createdAt: string;
  costUsd: number;
}

export interface AgentEvent {
  agentName: string;
  status: string; // ROUTED | START | DONE | REJECTED | RETRY | FAILED
  detail: string;
  createdAt: string;
}

export interface Usage {
  inputTokens: number;
  outputTokens: number;
  costUsd: number;
  calls: number;
  cacheHits: number;
  retries: number;
}

export interface RunDetail extends RunSummary {
  finalAnswer: string | null;
  usage: Usage;
  events: AgentEvent[];
}

export interface Health {
  status: string;
  storage: "mysql" | "memory";
}

export interface ProviderInfo {
  name: string;
  label: string;
  available: boolean;
  note: string;
}

// The agents the Conductor can route a request to (same list as AgentFactory.TYPES in the backend)
export const AGENTS = [
  { type: "planner", label: "Planner", does: "makes plans and steps" },
  { type: "researcher", label: "Researcher", does: "explains and researches topics" },
  { type: "coder", label: "Coder", does: "writes and fixes code" },
  { type: "reviewer", label: "Reviewer", does: "checks and critiques work" },
  { type: "summarizer", label: "Summarizer", does: "shortens text" },
  { type: "translator", label: "Translator", does: "translates text" },
] as const;
