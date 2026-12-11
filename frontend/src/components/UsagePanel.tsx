import type { Usage } from "../types";

function money(v: number): string {
  if (v === 0) return "$0.00";
  return v < 0.01 ? "$" + v.toFixed(6) : "$" + v.toFixed(4);
}

/** The token and cost report produced by the TokenCountingClient decorator. */
export default function UsagePanel({ usage, provider }: { usage: Usage; provider: string }) {
  const items: [string, string][] = [
    ["Input tokens", usage.inputTokens.toLocaleString()],
    ["Output tokens", usage.outputTokens.toLocaleString()],
    ["Estimated cost", money(usage.costUsd)],
    ["AI calls", String(usage.calls)],
    ["Served from cache", String(usage.cacheHits)],
    ["Retries", String(usage.retries)],
  ];
  return (
    <>
      <div className="usage">
        {items.map(([label, value]) => (
          <div key={label} className="stat"><strong>{value}</strong><small>{label}</small></div>
        ))}
      </div>
      {provider === "mock" || provider === "flaky" ? (
        <p className="muted note">The mock provider is free, so cost is $0. Cached calls cost nothing.</p>
      ) : (
        <p className="muted note">Cost is an estimate from the per-million-token prices in application.properties.</p>
      )}
    </>
  );
}
