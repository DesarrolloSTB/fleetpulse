import { useMemo } from "react";
import { duration } from "@fleetpulse/ui";
import { cutAt, lineKm, type Line } from "../map/lines";
import { useTexts } from "../shared/language";
import { TRIP_TEXTS } from "./texts";
import "./tripProgress.css";

export interface TripProgressProps {
  line: Line;
  /** Where the vehicle is. */
  position: [number, number] | null;
  /** When it arrives, if the API knows it (FTW-377). */
  expectedArrival?: string | null;
  /** Only the bar and the part, for a small place. */
  short?: boolean;
}

/** "3 h 45 min", or nothing when nobody knows it. */
export function timeLeft(expectedArrival?: string | null): string | undefined {
  const minutes = (Date.parse(expectedArrival ?? "") - Date.now()) / 60_000;
  return minutes >= 1 ? duration(minutes) : undefined;
}

/** The kilometers of the planned line, and the part of it that the vehicle already drove. */
export function useDriven(line: Line, position: TripProgressProps["position"]) {
  const km = useMemo(() => lineKm(line), [line]);
  const share = useMemo(() => (position && km > 0 ? lineKm(cutAt(line, position).done) / km : 0), [line, km, position]);
  return { km, share, left: (km * (1 - share)).toFixed(0) };
}

/** How much of the planned line the vehicle already drove, and what is left. */
export function TripProgress({ line, position, expectedArrival, short = false }: TripProgressProps) {
  const t = useTexts(TRIP_TEXTS);
  const { km, share, left } = useDriven(line, position);
  const time = timeLeft(expectedArrival);
  const part = `${Math.round(share * 100)} %`;
  return (
    <span className={`fp-trip-progress${short ? " fp-trip-progress--short" : ""}`}>
      <progress value={share} max={1} aria-label={t.progress} />
      <small>{short ? (time ?? part) : t.ofKm(part, km.toFixed(0))}</small>
      {!short && <small>{[t.kmLeft(left), time].filter(Boolean).join(" · ")}</small>}
    </span>
  );
}
