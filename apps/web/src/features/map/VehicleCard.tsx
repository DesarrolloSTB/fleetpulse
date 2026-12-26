import { useLayoutEffect, useRef } from "react";
import { useMap } from "react-leaflet";
import { liquidGlass, VehicleMapState, type MapState } from "@fleetpulse/ui";
import { timeAgo } from "../shared/format";
import { engineText, movementText, reportsNow, type VehicleRow } from "../vehicles/vehicleRow";
import { freeArea, placeCard } from "./placeCard";
import { SpeedRing } from "./SpeedRing";

interface VehicleCardProps {
  row: VehicleRow & { position: [number, number] };
  state: MapState;
}

/** What the map shows of the vehicle under the mouse, or under a finger that stays on it: a drop of glass that comes out of its marker (FTW-243). */
export function VehicleCard({ row, state }: VehicleCardProps) {
  const map = useMap();
  const card = useRef<HTMLSpanElement>(null);

  // On every render: the vehicle moves and its lines change.
  useLayoutEffect(() => {
    const element = card.current!;
    const size = { width: element.offsetWidth, height: element.offsetHeight };
    const { x, y } = placeCard(map.latLngToContainerPoint(row.position), freeArea(map), size);
    element.style.setProperty("--x", `${x}px`);
    element.style.setProperty("--y", `${y}px`);
  });
  useLayoutEffect(() => liquidGlass(card.current!), []);

  return (
    <span className={`fp-marker__card fp-marker__card--${state} fp-glass`} ref={card}>
      <span className="fp-marker__head">
        <SpeedRing type={row.type} kmh={reportsNow(row) ? (row.kmh ?? 0) : 0} />
        <span>
          <strong>{row.plate}</strong>
          <small>{row.model}</small>
        </span>
      </span>
      <span className="fp-marker__now">
        <b>{row.speed}</b>
        <VehicleMapState state={state} label={state === "normal" ? movementText(row) : undefined} />
      </span>
      {row.stoppedAt && (
        <span className="fp-marker__fact">
          Stopped <b>{row.stoppedAt}</b>
        </span>
      )}
      <span className="fp-marker__fact">
        Last position <b>{row.recordedAt ? timeAgo(row.recordedAt) : row.lastPosition}</b>
        {row.recordedAt && <small>{row.lastPosition}</small>}
      </span>
      <span className="fp-marker__fact">
        Engine <b>{engineText(row.ignition)}</b>
      </span>
      <span className="fp-marker__fact">
        Battery <b>{row.battery}</b>
      </span>
    </span>
  );
}
