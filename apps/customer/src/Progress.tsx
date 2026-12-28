import { pageTexts } from "./texts";

/** The way of a load: what is done, what happens now and what is left. */
export function Progress({ now }: { now: number }) {
  return (
    <ol className="track-progress">
      {pageTexts().steps.map((title, index) => (
        <li key={title} data-step={index < now ? "done" : index === now ? "now" : "left"} aria-current={index === now ? "step" : undefined}>
          {title}
        </li>
      ))}
    </ol>
  );
}
