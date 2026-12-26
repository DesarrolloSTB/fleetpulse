import { useMemo } from "react";
import { Marker, Polyline } from "react-leaflet";
import type { TripRoute } from "../../model/trips";
import { cutAt, type Line } from "./lines";
import { stopIcon } from "./ShowLines";

export interface TripLineProps {
  line: Line;
  status: TripRoute["status"];
  /** Where its vehicle is. */
  position: [number, number] | null;
  color?: string;
  /** Text of the circle at the end, for a trip that waits. */
  number?: number;
  /** Another vehicle is selected. */
  quiet?: boolean;
  onClick?: () => void;
}

/** What the vehicle already drove is solid. What is left is clear, and a trip that waits is dotted (FTW-330). */
export function TripLine({ line, status, position, color = "", number, quiet = false, onClick }: TripLineProps) {
  const { done, rest } = useMemo(() => {
    if (status === "ARRIVED") return { done: line, rest: [] };
    return status === "ACTIVE" && position ? cutAt(line, position) : { done: [], rest: line };
  }, [line, status, position]);
  const fade = quiet ? 0.25 : 1;
  const common = { className: `fp-line fp-line--on ${color}`, interactive: onClick !== undefined, eventHandlers: { click: () => onClick?.() } };
  const waits = status === "PLANNED";
  return (
    <>
      <Polyline positions={rest} {...common} pathOptions={{ weight: 5, opacity: (waits ? 0.8 : 0.4) * fade, dashArray: waits ? "2 10" : undefined }} />
      <Polyline positions={done} {...common} pathOptions={{ weight: 5, opacity: fade }} />
      {!quiet && <Marker position={line.at(-1)!} icon={stopIcon(number ?? "", color)} interactive={false} keyboard={false} zIndexOffset={-9999} />}
    </>
  );
}
