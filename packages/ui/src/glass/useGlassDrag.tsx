import { useEffect, useState, type CSSProperties, type PointerEvent } from "react";
import { liquidGlass } from "./liquidGlass";

const DRAG_PIXELS = 6;
const PAGE_WAIT_MILLIS = 800;

/** The finger on the track: where it started and was last, the option or point under it, and how much the drop stretches. */
interface Press {
  from: number;
  last: number;
  at: number;
  moved: boolean;
  stretch: number;
}

export interface GlassDragOptions {
  /** Options of the same size, one after the other. */
  count: number;
  active: number;
  vertical?: boolean;
  /** The finger let the drop go over this option. A tap is a normal click of its button. */
  onDrop: (index: number) => void;
}

/** Props of a track whose drop of glass follows the finger or the mouse (FTW-240). GlassDrop goes inside. */
export function useGlassDrag({ count, active, vertical = false, onDrop }: GlassDragOptions) {
  const [press, setPress] = useState<Press | null>(null);
  // Where the finger let it go. The drop waits there for the new page, or it would go back and come again.
  const [chosen, setChosen] = useState<number | null>(null);
  const along = (event: PointerEvent<HTMLElement>) => (vertical ? event.clientY : event.clientX);

  useEffect(() => {
    if (chosen === null) return;
    const timer = setTimeout(setChosen, PAGE_WAIT_MILLIS, null);
    return () => clearTimeout(timer);
  }, [chosen]);

  /** Place of the finger in options: 0 is the center of the first one. */
  function place(event: PointerEvent<HTMLElement>) {
    const box = event.currentTarget.getBoundingClientRect();
    const part = (along(event) - (vertical ? box.top : box.left)) / (vertical ? box.height : box.width);
    return Math.min(Math.max(part * count - 0.5, 0), count - 1);
  }

  return {
    className: `fp-drag${vertical ? " fp-drag--vertical" : ""}${press ? " fp-drag--press" : ""}${press?.moved ? " fp-drag--move" : ""}`,
    style: { "--count": count, "--at": press?.at ?? chosen ?? active, "--stretch": press?.stretch ?? 0 } as CSSProperties,
    onPointerDown(event: PointerEvent<HTMLElement>) {
      setChosen(null);
      setPress({ from: along(event), last: along(event), at: Math.round(place(event)), moved: false, stretch: 0 });
    },
    onPointerMove(event: PointerEvent<HTMLElement>) {
      if (!press || (!press.moved && Math.abs(along(event) - press.from) < DRAG_PIXELS)) return;
      // From here the clicks of the buttons do not count: the drop follows the finger.
      event.currentTarget.setPointerCapture(event.pointerId);
      // Not event.movementX: not every browser has it. The mean with the last value avoids jumps.
      const speed = Math.min(Math.abs(along(event) - press.last) / 40, 0.24);
      setPress({ ...press, last: along(event), at: place(event), moved: true, stretch: (press.stretch * 2 + speed) / 3 });
    },
    onPointerUp() {
      if (!press) return;
      const index = Math.round(press.at);
      setPress(null);
      setChosen(index);
      if (press.moved) onDrop(index);
    },
    onPointerCancel: () => setPress(null),
  };
}

/** The selected option: a flat pill that becomes a drop of glass under the finger. */
export function GlassDrop() {
  return (
    <>
      <span className="fp-drag__pill" aria-hidden="true" />
      <span className="fp-drag__drop fp-glass" ref={liquidGlass} aria-hidden="true" />
    </>
  );
}
