export interface StepsProps {
  /** The number of the step of now; -1 before the start. */
  now: number;
  steps: { title: string; text?: string }[];
}

/** The way of a delivery: what is done, what happens now and what is left. */
export function Steps({ now, steps }: StepsProps) {
  return (
    <ol className="track-steps">
      {steps.map(({ title, text }, index) => (
        <li key={title} data-step={index < now ? "done" : index === now ? "now" : "left"} aria-current={index === now ? "step" : undefined}>
          <strong>{title}</strong>
          <span>{text}</span>
        </li>
      ))}
    </ol>
  );
}
