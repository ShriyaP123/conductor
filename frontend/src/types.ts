// These mirror the Java records in com.conductor.persistence.Models and com.conductor.llm.Usage

export type RunStatus = "RUNNING" | "COMPLETED" | "FAILED" | "CANCELLED" | "STOPPED";

export interface RunSummary {
  id: number;
  goal: string;
  provider: string;
  agent: string; // agent(s) the Conductor routed this request to, e.g. "coder" or "researcher+coder" ("" until routed)
  status: RunStatus;
  createdAt: string;
  costUsd: number;
}

export interface AgentEvent {
  agentName: string;
  status: string; // ROUTED | START | DONE | REJECTED | RETRY | FAILED | CANCELLED | STOPPED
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
  documentName?: string | null;   // the PDF attached to this run, if any
  imageCount?: number;            // how many pictures were attached
  perAgent: Record<string, Usage>; // tokens and cost by agent ("conductor" = the AI router)
}

/** Everything the user can choose for one run. */
export interface StartOptions {
  goal: string;
  provider: string;
  agent: string;
  review: boolean;
  agentProviders?: Record<string, string>; // e.g. { planner: "openai", coder: "claude" }
  maxCostUsd?: number;
  maxTokens?: number;
  documentName?: string;   // an attached PDF: its name and extracted text
  document?: string;
  images?: { mediaType: string; data: string }[];   // pasted or attached pictures
  reuseFrom?: number;        // "Edit and run": keep the PDF / images of this earlier run
  reuseDocument?: boolean;
  reuseImages?: boolean;
}

export interface UploadedDocument {
  name: string;
  pages: number;
  chars: number;
  approxTokens: number;
  truncated: boolean;
  text: string;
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
