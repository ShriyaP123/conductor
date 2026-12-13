/** The Conductor mark: one hub (the Conductor) connected to the AI models it orchestrates. Uses the current text colour. */
export default function Logo({ size = 24 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 64 64" role="img" aria-label="Conductor" fill="none">
      <g stroke="currentColor" strokeWidth="3" strokeLinecap="round" opacity=".7">
        <path d="M32 32 L32 14 M32 32 L16.4 41 M32 32 L47.6 41" />
      </g>
      <circle cx="32" cy="32" r="8" fill="currentColor" />
      <circle cx="32" cy="32" r="3.2" fill="var(--brand)" />
      <circle cx="32" cy="13" r="5" fill="currentColor" />
      <circle cx="15.5" cy="41.5" r="5" fill="currentColor" />
      <circle cx="48.5" cy="41.5" r="5" fill="currentColor" />
    </svg>
  );
}
