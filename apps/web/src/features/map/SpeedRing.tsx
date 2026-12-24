import type { CSSProperties } from "react";
import type { Vehicle } from "../../model/vehicle";
import { VehicleIcon } from "../vehicles/VehicleIcon";

/** The ring is full at this speed. */
const FULL_KMH = 120;

/** Silhouette of the vehicle inside a ring that fills with its speed (FTW-243). The number is always next to it. */
export function SpeedRing({ type, kmh }: { type: Vehicle["type"]; kmh: number }) {
  const part = Math.min(kmh / FULL_KMH, 1);
  return (
    <span className="fp-speed-ring" style={{ "--part": part } as CSSProperties}>
      <svg viewBox="0 0 52 52" aria-hidden="true">
        <circle cx="26" cy="26" r="23" />
        <circle cx="26" cy="26" r="23" pathLength="1" className="fp-speed-ring__value" />
      </svg>
      <VehicleIcon type={type} />
    </span>
  );
}
