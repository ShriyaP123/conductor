import type { AgentEvent } from "../types";
import { assignmentText, assignments } from "../format";

/** The answer. A multi-step answer is shown as one section per agent, each tagged with its provider and model. */
export default function AnswerPanel({ answer, events }: { answer: string; events: AgentEvent[] }) {
  const provider = assignments(events);
  // Multi-step answers are written by the backend as "## Agent" sections
  const parts = answer.split(/^## (\w+)\n/m);        // ["", "Summarizer", "text", "Coder", "text"]
  const sections: { agent: string; text: string }[] = [];
  for (let i = 1; i + 1 < parts.length; i += 2) sections.push({ agent: parts[i], text: parts[i + 1].trim() });

  if (sections.length < 2) return <p>{answer}</p>;
  return (
    <div className="answer-sections">
      {sections.map((s, i) => (
        <section key={i} className="answer-section">
          <h3>
            <span className="step-num" aria-hidden="true">{i + 1}</span>
            {s.agent}
            {provider[s.agent.toLowerCase()] && <span className="ptag">{assignmentText(provider[s.agent.toLowerCase()])}</span>}
          </h3>
          <p>{s.text}</p>
        </section>
      ))}
    </div>
  );
}
