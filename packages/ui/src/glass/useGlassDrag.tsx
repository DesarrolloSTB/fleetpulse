import { useEffect, useRef, useState, type CSSProperties, type PointerEvent } from "react";
import { liquidGlass } from "./liquidGlass";

const DRAG_PIXELS = 6;
const ARRIVE_MILLIS = 380;
const PAGE_WAIT_MILLIS = 800;

/** The finger on the track: where it started and was last, the option or point under it, and how much the drop stretches. */
interface Finger {
  from: number;
  last: number;
  at: number;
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

/** Moves only the drop, without React: a render of the whole bar for each move of the finger is slow on a phone.
 *  Without a finger the drop takes its place from the track again. */
function moveDrop(track: HTMLElement, finger: Finger | null) {
  for (const part of track.querySelectorAll<HTMLElement>(".fp-drag__pill, .fp-drag__drop")) {
    part.style.setProperty("--at", finger && String(finger.at));
    part.style.setProperty("--stretch", finger && String(finger.stretch));
  }
}

/** Props of a track whose drop of glass follows the finger or the mouse (FTW-240). GlassDrop goes inside. */
export function useGlassDrag({ count, active, vertical = false, onDrop }: GlassDragOptions) {
  const finger = useRef<Finger | null>(null);
  const [state, setState] = useState<"" | "press" | "move" | "arrive">("");
  // Where the finger is or let it go. The drop waits there for the new page, or it would go back and come again.
  const [chosen, setChosen] = useState<number | null>(null);
  const along = (event: PointerEvent<HTMLElement>) => (vertical ? event.clientY : event.clientX);

  useEffect(() => {
    if (state === "press" || state === "move" || chosen === null) return;
    // After the finger it is glass until it arrives, and then a pill.
    const timer = state === "arrive" ? setTimeout(setState, ARRIVE_MILLIS, "") : setTimeout(setChosen, PAGE_WAIT_MILLIS, null);
    return () => clearTimeout(timer);
  }, [state, chosen]);

  /** Place of the finger in options: 0 is the center of the first one. */
  function place(event: PointerEvent<HTMLElement>) {
    const box = event.currentTarget.getBoundingClientRect();
    const part = (along(event) - (vertical ? box.top : box.left)) / (vertical ? box.height : box.width);
    return Math.min(Math.max(part * count - 0.5, 0), count - 1);
  }

  function letGo(track: HTMLElement, index: number | null) {
    finger.current = null;
    moveDrop(track, null);
    setChosen(index);
    setState(index === null ? "" : "arrive");
  }

  return {
    className: `fp-drag${vertical ? " fp-drag--vertical" : ""}${state && " fp-drag--press"}${state === "move" ? " fp-drag--move" : ""}`,
    style: { "--count": count, "--at": chosen ?? active } as CSSProperties,
    onPointerDown(event: PointerEvent<HTMLElement>) {
      const at = Math.round(place(event));
      finger.current = { from: along(event), last: along(event), at, stretch: 0 };
      setChosen(at);
      setState("press");
    },
    onPointerMove(event: PointerEvent<HTMLElement>) {
      const now = finger.current;
      if (!now || (state !== "move" && Math.abs(along(event) - now.from) < DRAG_PIXELS)) return;
      if (state !== "move") {
        // From here the clicks of the buttons do not count: the drop follows the finger.
        event.currentTarget.setPointerCapture(event.pointerId);
        setState("move");
      }
      // Not event.movementX: not every browser has it. The mean with the last value avoids jumps.
      const speed = Math.min(Math.abs(along(event) - now.last) / 40, 0.24);
      now.stretch = (now.stretch * 2 + speed) / 3;
      now.last = along(event);
      now.at = place(event);
      moveDrop(event.currentTarget, now);
    },
    onPointerUp(event: PointerEvent<HTMLElement>) {
      if (!finger.current) return;
      const index = Math.round(finger.current.at);
      letGo(event.currentTarget, index);
      if (state === "move") onDrop(index);
    },
    onPointerCancel(event: PointerEvent<HTMLElement>) {
      letGo(event.currentTarget, null);
    },
  };
}

/** The selected option: a flat pill that becomes a drop of glass under the finger. */
export function GlassDrop() {
  return (
    <>
      <span className="fp-drag__pill" aria-hidden="true" />
      <span className="fp-drag__drop" aria-hidden="true">
        <span className="fp-drag__glass fp-glass" ref={liquidGlass} />
      </span>
    </>
  );
}
