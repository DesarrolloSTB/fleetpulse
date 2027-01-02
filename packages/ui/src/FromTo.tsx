/** Three points that go forward, from light to strong. A screen reader skips them (FTW-378). */
export const WayMark = () => (
  <svg className="fp-way-mark" viewBox="1 0 27 14" aria-hidden="true">
    <path d="M1 1h4.6l4 6-4 6H1l4-6z" />
    <path d="M10 1h4.6l4 6-4 6H10l4-6z" />
    <path d="M19 1h4.6l4 6-4 6H19l4-6z" />
  </svg>
);

export interface FromToProps {
  from: string;
  to: string;
  /** What a screen reader says between the two places: "to". */
  word: string;
}

/** From where to where. A long pair of names breaks beside the mark, and not inside a name. */
export const FromTo = ({ from, to, word }: FromToProps) => (
  <span className="fp-from-to">
    <span>{from}</span> <WayMark />
    <span className="fp-sr-only">{word}</span> <span>{to}</span>
  </span>
);
