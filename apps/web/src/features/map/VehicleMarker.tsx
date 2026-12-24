import { divIcon } from "leaflet";
import { memo, useMemo } from "react";
import { Marker, Tooltip } from "react-leaflet";
import { MAP_STATES, VehicleMapState, type MapState } from "@fleetpulse/ui";
import { VehicleIcon, vehicleIconClass } from "../vehicles/VehicleIcon";
import type { VehicleRow } from "../vehicles/vehicleRow";

export interface VehicleMarkerProps {
  row: VehicleRow & { position: [number, number] };
  state: MapState;
  selected: boolean;
  onSelect: (id: string) => void;
}

/** Color, symbol and silhouette, so the state is never shown by color alone (NFR-05). Only fixed values: no user text in this HTML. */
function pinIcon(type: VehicleRow["type"], state: MapState, selected: boolean) {
  const symbol = MAP_STATES.find((entry) => entry.state === state)?.icon ?? "";
  return divIcon({
    className: "fp-pin-anchor",
    html: `<span class="fp-pin fp-pin--${state}${selected ? " fp-pin--selected" : ""}"><span class="${vehicleIconClass(type)}"></span><span class="fp-pin__state">${symbol}</span></span>`,
    iconSize: [40, 40],
  });
}

/** One marker: renders again only when its own row changes (FTW-223). */
export const VehicleMarker = memo(function VehicleMarker({ row, state, selected, onSelect }: VehicleMarkerProps) {
  const icon = useMemo(() => pinIcon(row.type, state, selected), [row.type, state, selected]);
  const handlers = useMemo(() => ({ click: () => onSelect(row.id) }), [onSelect, row.id]);
  return (
    <Marker position={row.position} icon={icon} zIndexOffset={selected ? 1000 : 0} eventHandlers={handlers}>
      <Tooltip direction="auto" offset={[28, 0]} opacity={1} className="fp-marker__label">
        <span className="fp-marker__card">
          <span className="fp-marker__head">
            <VehicleIcon type={row.type} />
            <span>
              <strong>{row.plate}</strong>
              <small>{row.model}</small>
            </span>
          </span>
          <VehicleMapState state={state} />
          <span className="fp-marker__fact">
            Speed <b>{row.speed}</b>
          </span>
          {row.stoppedAt && (
            <span className="fp-marker__fact">
              Stopped <b>{row.stoppedAt}</b>
            </span>
          )}
          <span className="fp-marker__fact">
            Last position <b>{row.lastPosition}</b>
          </span>
        </span>
      </Tooltip>
    </Marker>
  );
});
