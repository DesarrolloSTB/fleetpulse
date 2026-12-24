import { useState, type CSSProperties, type InputHTMLAttributes } from "react";
import { liquidGlass } from "./liquidGlass";

export interface GlassSliderProps extends Omit<InputHTMLAttributes<HTMLInputElement>, "type"> {
  min: number;
  max: number;
  value: number;
}

/** A normal range input whose thumb becomes a drop of glass while it is dragged (FTW-243). */
export function GlassSlider({ min, max, value, ...props }: GlassSliderProps) {
  const [pressed, setPressed] = useState(false);
  const part = max > min ? (value - min) / (max - min) : 0;
  return (
    <span className={`fp-slider${pressed ? " fp-slider--press" : ""}`} style={{ "--part": part } as CSSProperties}>
      <input
        {...props}
        type="range"
        min={min}
        max={max}
        value={value}
        onPointerDown={() => setPressed(true)}
        onPointerUp={() => setPressed(false)}
        onPointerCancel={() => setPressed(false)}
      />
      <span className="fp-slider__drop fp-glass" ref={liquidGlass} aria-hidden="true" />
    </span>
  );
}
