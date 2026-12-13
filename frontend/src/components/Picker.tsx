import { useEffect, useId, useRef, useState } from "react";

export interface PickerOption {
  value: string;
  title: string;
  description?: string;
  disabled?: boolean;
}

/** A model-style chooser: a small button that opens a list with a title and a short description per choice. */
export default function Picker({ value, options, onChange, label, shortLabel, help, buttonText, disabled }: {
  value: string;
  options: PickerOption[];
  onChange: (value: string) => void;
  label: string;          // what this chooses, shown as the menu heading and read by screen readers
  shortLabel: string;     // a one-word name shown on the button, e.g. "Agent"
  help: string;           // one plain sentence under the menu heading
  buttonText: string;     // what the button shows for the current choice
  disabled?: boolean;
}) {
  const [open, setOpen] = useState(false);
  const root = useRef<HTMLDivElement>(null);
  const id = useId();

  useEffect(() => {
    if (!open) return;
    const away = (e: MouseEvent) => { if (!root.current?.contains(e.target as Node)) setOpen(false); };
    const esc = (e: KeyboardEvent) => { if (e.key === "Escape") setOpen(false); };
    document.addEventListener("mousedown", away);
    document.addEventListener("keydown", esc);
    return () => { document.removeEventListener("mousedown", away); document.removeEventListener("keydown", esc); };
  }, [open]);

  return (
    <div className="picker" ref={root}>
      <button type="button" className="picker-btn" disabled={disabled} aria-haspopup="listbox" aria-expanded={open}
              aria-label={label + ": " + buttonText} title={help} onClick={() => setOpen(!open)}>
        <span className="picker-label">{shortLabel}</span>
        <span className="picker-text">{buttonText}</span>
        <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <path d="M6 9l6 6 6-6" />
        </svg>
      </button>
      {open && (
        <div className="picker-menu" role="listbox" aria-labelledby={id}>
          <div className="picker-heading" id={id}>{label}</div>
          <p className="picker-help">{help}</p>
          {options.map((o) => (
            <button type="button" key={o.value} role="option" aria-selected={o.value === value} disabled={o.disabled}
                    className={"picker-item" + (o.value === value ? " selected" : "")}
                    onClick={() => { onChange(o.value); setOpen(false); }}>
              <span className="picker-item-text">
                <span className="picker-item-title">{o.title}</span>
                {o.description && <span className="picker-item-desc">{o.description}</span>}
              </span>
              {o.value === value && (
                <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                  <path d="M5 12l5 5L20 7" />
                </svg>
              )}
            </button>
          ))}
        </div>
      )}
    </div>
  );
}
