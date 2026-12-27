const STEPS = ["Ready", "On the way", "Near you", "Delivered"];

/** The way of a load: what is done, what happens now and what is left. */
export function Progress({ now }: { now: number }) {
  return (
    <ol className="track-progress">
      {STEPS.map((title, index) => (
        <li key={title} data-step={index < now ? "done" : index === now ? "now" : "left"} aria-current={index === now ? "step" : undefined}>
          {title}
        </li>
      ))}
    </ol>
  );
}
