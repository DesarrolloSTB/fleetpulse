import { memo, useCallback } from "react";
import { CircleMarker, Tooltip } from "react-leaflet";
import { VehicleMapState, type MapState } from "@fleetpulse/ui";
import type { VehicleRow } from "../vehicles/vehicleRow";

export interface VehicleMarkerProps {
  row: VehicleRow & { position: [number, number] };
  state: MapState;
  onSelect: (id: string) => void;
}

/** One marker: renders again only when its own row changes (FTW-223). */
export const VehicleMarker = memo(function VehicleMarker({ row, state, onSelect }: VehicleMarkerProps) {
  const handleClick = useCallback(() => onSelect(row.id), [onSelect, row.id]);
  return (
    <CircleMarker
      center={row.position}
      radius={8}
      className={`fp-marker fp-marker--${state}`}
      eventHandlers={{ click: handleClick }}
    >
      {/* Hover card of the marker: plate, state, speed and last update (FTW-178). */}
      <Tooltip direction="top" offset={[0, -10]} className="fp-marker__label">
        <span className="fp-marker__card">
          <VehicleMapState state={state} label={row.plate} />
          <span>{row.speed}</span>
          {row.status === "stopped" && <span>Tracking stopped{row.stoppedAt && ` · ${row.stoppedAt}`}</span>}
          <span>Last position · {row.lastPosition}</span>
        </span>
      </Tooltip>
    </CircleMarker>
  );
});
