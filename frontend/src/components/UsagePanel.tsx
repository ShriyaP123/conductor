import type { AgentEvent, Usage } from "../types";
import { assignmentText, assignments, money, providerName } from "../format";

/** The token and cost report produced by the TokenCountingClient decorators (one per agent). */
export default function UsagePanel({ usage, perAgent, events, defaultProvider }: {
  usage: Usage;
  perAgent: Record<string, Usage>;
  events: AgentEvent[];
  defaultProvider: string;      // used for the AI router and for older runs that did not record providers
}) {
  const items: [string, string][] = [
    ["Input tokens", usage.inputTokens.toLocaleString()],
    ["Output tokens", usage.outputTokens.toLocaleString()],
    ["Estimated cost", money(usage.costUsd)],
    ["AI calls", String(usage.calls)],
    ["Served from cache", String(usage.cacheHits)],
    ["Retries", String(usage.retries)],
  ];
  const agents = Object.entries(perAgent ?? {});
  const provider = assignments(events);
  return (
    <>
      <div className="usage">
        {items.map(([label, value]) => (
          <div key={label} className="stat"><strong>{value}</strong><small>{label}</small></div>
        ))}
      </div>
      {agents.length > 0 && (
        <div className="table-wrap">
        <table className="breakdown">
          <thead>
            <tr><th>Agent</th><th>Provider</th><th>Input</th><th>Output</th><th>Cost</th><th>Calls</th><th>Cached</th><th>Retries</th></tr>
          </thead>
          <tbody>
            {agents.map(([name, u]) => (
              <tr key={name}>
                <td>{name === "conductor" ? "conductor (AI router)" : name}</td>
                <td>{assignmentText(provider[name]) || providerName(defaultProvider)}</td>
                <td>{u.inputTokens.toLocaleString()}</td>
                <td>{u.outputTokens.toLocaleString()}</td>
                <td>{money(u.costUsd)}</td>
                <td>{u.calls}</td>
                <td>{u.cacheHits}</td>
                <td>{u.retries}</td>
              </tr>
            ))}
          </tbody>
          {agents.length > 1 && (
            <tfoot>
              <tr>
                <td>Total</td><td></td>
                <td>{usage.inputTokens.toLocaleString()}</td>
                <td>{usage.outputTokens.toLocaleString()}</td>
                <td>{money(usage.costUsd)}</td>
                <td>{usage.calls}</td>
                <td>{usage.cacheHits}</td>
                <td>{usage.retries}</td>
              </tr>
            </tfoot>
          )}
        </table>
        </div>
      )}
      <p className="muted note">Cost is an estimate from the per-million-token prices in application.properties. Cached calls cost nothing.</p>
    </>
  );
}
