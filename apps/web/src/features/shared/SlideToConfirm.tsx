import { useRef, type PointerEvent } from "react";
import arrowIcon from "../../assets/arrow.svg";
import "./slideToConfirm.css";

/** Pixels of the track that the circle covers, with its margins. */
const CIRCLE = 56;
/** From here it counts as the end: a finger does not have to be exact. */
const END = 0.94;

export interface SlideToConfirmProps {
  label: string;
  /** Saving: the circle stays at the end. */
  busy: boolean;
  onSlide: () => void;
  /** A keyboard or a screen reader cannot slide. The owner of this component has to ask before. */
  onPress: () => void;
}

/** A tap does nothing: the circle has to go to the end (FTW-348). It moves without a render of React, to follow the finger. */
export function SlideToConfirm({ label, busy, onSlide, onPress }: SlideToConfirmProps) {
  const track = useRef<HTMLDivElement>(null);
  const drag = useRef<{ from: number; room: number; done: number } | null>(null);

  function move(done: number) {
    track.current!.style.setProperty("--done", String(done));
  }

  function start(event: PointerEvent<HTMLButtonElement>) {
    if (busy) return;
    event.currentTarget.setPointerCapture(event.pointerId);
    drag.current = { from: event.clientX, room: track.current!.clientWidth - CIRCLE, done: 0 };
    track.current!.dataset.dragging = "";
  }

  function follow(event: PointerEvent) {
    const now = drag.current;
    if (!now) return;
    now.done = Math.min(1, Math.max(0, (event.clientX - now.from) / now.room));
    move(now.done);
  }

  function end(finished: boolean) {
    drag.current = null;
    delete track.current!.dataset.dragging;
    move(0);
    if (finished) onSlide();
  }

  return (
    <div ref={track} className="fp-slide" data-busy={busy || undefined}>
      <span className="fp-slide__trail" />
      <span className="fp-slide__label" aria-hidden="true">
        {label}
      </span>
      <button
        type="button"
        className="fp-slide__circle"
        aria-label={label}
        disabled={busy}
        onPointerDown={start}
        onPointerMove={follow}
        onPointerUp={() => end((drag.current?.done ?? 0) >= END)}
        onPointerCancel={() => end(false)}
        // Only a real click of a finger or a mouse has a number of clicks.
        onClick={(event) => event.detail === 0 && onPress()}
      >
        <span className="fp-icon" style={{ maskImage: `url("${arrowIcon}")` }} aria-hidden="true" />
      </button>
    </div>
  );
}
