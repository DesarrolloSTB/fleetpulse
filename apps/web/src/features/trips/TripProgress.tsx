import { useMemo } from "react";
import { cutAt, lineKm, type Line } from "../map/lines";
import "./tripProgress.css";

export interface TripProgressProps {
  line: Line;
  /** Where the vehicle is. */
  position: [number, number] | null;
  /** Only the bar and the part, for a small place. */
  short?: boolean;
}

/** How much of the planned line the vehicle already drove. */
export function TripProgress({ line, position, short = false }: TripProgressProps) {
  const km = useMemo(() => lineKm(line), [line]);
  const share = useMemo(() => (position && km > 0 ? lineKm(cutAt(line, position).done) / km : 0), [line, km, position]);
  const part = `${Math.round(share * 100)} %`;
  return (
    <span className={`fp-trip-progress${short ? " fp-trip-progress--short" : ""}`}>
      <progress value={share} max={1} aria-label="Part of the way" />
      <small>{short ? part : `${part} of ${km.toFixed(0)} km`}</small>
      {!short && <small>{(km * (1 - share)).toFixed(0)} km left</small>}
    </span>
  );
}
