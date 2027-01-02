import { useEffect, useRef, type ReactNode } from "react";

export interface OpenCardProps {
  open: boolean;
  onToggle: () => void;
  /** Color of its line on the map. */
  color?: string;
  title: ReactNode;
  /** What the closed card says. All of it is the button that opens it. */
  summary: ReactNode;
  /** Only in the open card. */
  children: ReactNode;
}

/** A card of a list over a map. A tap on the map can also open it, so the list goes to it (FTW-331). */
export function OpenCard({ open, onToggle, color = "", title, summary, children }: OpenCardProps) {
  const card = useRef<HTMLLIElement>(null);
  useEffect(() => {
    const behavior = window.matchMedia("(prefers-reduced-motion: reduce)").matches ? "auto" : "smooth";
    if (open) card.current!.scrollIntoView({ block: "nearest", behavior });
  }, [open]);
  return (
    <li ref={card} className={`fp-map-card ${color}`} data-open={open}>
      <button type="button" className="fp-map-card__open" aria-expanded={open} onClick={onToggle}>
        <strong>{title}</strong>
        {summary}
      </button>
      {open && children}
    </li>
  );
}
