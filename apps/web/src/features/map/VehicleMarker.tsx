import { divIcon } from "leaflet";
import { memo, useMemo } from "react";
import { Marker, Tooltip } from "react-leaflet";
import { MAP_STATES, VehicleMapState, type MapState } from "@fleetpulse/ui";
import { liquidGlass } from "../../glass/liquidGlass";
import { vehicleIconClass } from "../vehicles/VehicleIcon";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { VehicleCard } from "./VehicleCard";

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

/** One marker: the pointer opens its card, a click selects it and leaves the state on the map (FTW-240). It renders again only when its own row changes (FTW-223). */
export const VehicleMarker = memo(function VehicleMarker({ row, state, selected, onSelect }: VehicleMarkerProps) {
  const icon = useMemo(() => pinIcon(row.type, state, selected), [row.type, state, selected]);
  const handlers = useMemo(() => ({ click: () => onSelect(row.id) }), [onSelect, row.id]);
  return (
    <Marker position={row.position} icon={icon} zIndexOffset={selected ? 1000 : 0} eventHandlers={handlers}>
      {selected ? (
        <Tooltip key="state" permanent direction="bottom" offset={[0, 26]} opacity={1} className="fp-marker__label">
          <span className="fp-marker__state fp-glass" ref={liquidGlass}>
            <VehicleMapState state={state} />
          </span>
        </Tooltip>
      ) : (
        <Tooltip key="card" direction="auto" offset={[28, 0]} opacity={1} className="fp-marker__label">
          <VehicleCard row={row} state={state} />
        </Tooltip>
      )}
    </Marker>
  );
});
