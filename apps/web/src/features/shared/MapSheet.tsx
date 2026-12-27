import { useLayoutEffect, useRef, type ReactNode } from "react";

export interface MapSheetProps {
  label: string;
  /** What it shows: each new content starts in the middle. */
  view: string;
  map: ReactNode;
  children: ReactNode;
}

/** The card of a phone that slides over a map: the finger takes it up, or down to see more map (FTW-279, FTW-328). */
export function MapSheet({ label, view, map, children }: MapSheetProps) {
  const sheet = useRef<HTMLDivElement>(null);
  const middle = useRef<HTMLSpanElement>(null);
  useLayoutEffect(() => {
    const box = sheet.current!;
    const toMiddle = () => (box.scrollTop = middle.current!.offsetTop);
    toMiddle();
    // Inside a window that is not open yet the card has no size, and it goes to the middle when it gets one.
    let hidden = true;
    const observer = new ResizeObserver(() => {
      if (hidden && box.clientHeight > 0) toMiddle();
      hidden = box.clientHeight === 0;
    });
    observer.observe(box);
    return () => observer.disconnect();
  }, [view]);
  return (
    <div className="fp-sheet" ref={sheet}>
      {map}
      <span className="fp-sheet__middle" ref={middle} />
      <section className="fp-sheet__panel" aria-label={label}>
        {children}
      </section>
    </div>
  );
}
