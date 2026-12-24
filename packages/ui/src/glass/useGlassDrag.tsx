import { useState, type CSSProperties, type PointerEvent } from "react";
import { liquidGlass } from "./liquidGlass";

const DRAG_PIXELS = 6;

/** The finger on the track: where it started, the option or point under it, and how much the drop stretches. */
interface Press {
  from: number;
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
  const along = (event: PointerEvent<HTMLElement>) => (vertical ? event.clientY : event.clientX);

  /** Place of the finger in options: 0 is the center of the first one. */
  function place(event: PointerEvent<HTMLElement>) {
    const box = event.currentTarget.getBoundingClientRect();
    const part = (along(event) - (vertical ? box.top : box.left)) / (vertical ? box.height : box.width);
    return Math.min(Math.max(part * count - 0.5, 0), count - 1);
  }

  return {
    className: `fp-drag${vertical ? " fp-drag--vertical" : ""}${press ? " fp-drag--press" : ""}${press?.moved ? " fp-drag--move" : ""}`,
    style: { "--count": count, "--at": press?.at ?? active, "--stretch": press?.stretch ?? 0 } as CSSProperties,
    onPointerDown(event: PointerEvent<HTMLElement>) {
      setPress({ from: along(event), at: Math.round(place(event)), moved: false, stretch: 0 });
    },
    onPointerMove(event: PointerEvent<HTMLElement>) {
      if (!press || (!press.moved && Math.abs(along(event) - press.from) < DRAG_PIXELS)) return;
      // From here the clicks of the buttons do not count: the drop follows the finger.
      event.currentTarget.setPointerCapture(event.pointerId);
      const speed = Math.abs(vertical ? event.movementY : event.movementX);
      setPress({ ...press, at: place(event), moved: true, stretch: Math.min(speed / 40, 0.3) });
    },
    onPointerUp() {
      setPress(null);
      if (press?.moved) onDrop(Math.round(press.at));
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
