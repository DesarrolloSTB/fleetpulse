import { divIcon, type Marker as LeafletMarker } from "leaflet";
import { memo, useMemo, useRef, useState } from "react";
import { Marker, Tooltip, useMap } from "react-leaflet";
import { MAP_STATES, VehicleMapState, type MapState, liquidGlass, useSlide } from "@fleetpulse/ui";
import { vehicleIconClass } from "../vehicles/VehicleIcon";
import { movementText, type VehicleRow } from "../vehicles/vehicleRow";
import { VehicleCard } from "./VehicleCard";

export interface VehicleMarkerProps {
  row: VehicleRow & { position: [number, number] };
  state: MapState;
  selected: boolean;
  /** Its plate is always beside it. */
  named?: boolean;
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

/** False on a phone: its browser also sends mouse events after a tap. */
const hasMouse = () => window.matchMedia("(hover: hover) and (pointer: fine)").matches;

/** One marker: the mouse over it, or a long press on a phone, opens its card; a click selects it and leaves the state on the map (FTW-240). It renders again only when its own row changes (FTW-223). */
export const VehicleMarker = memo(function VehicleMarker({ row, state, selected, named = false, onSelect }: VehicleMarkerProps) {
  const icon = useMemo(() => pinIcon(row.type, state, selected), [row.type, state, selected]);
  const map = useMap();
  const marker = useRef<LeafletMarker>(null);
  // Only the first place: useSlide moves the marker from there.
  const [start] = useState(row.position);
  useSlide(marker, row.position, row.recordedAt);
  const [open, setOpen] = useState(false);
  const handlers = useMemo(() => {
    const close = () => setOpen(false);
    return {
      click: () => {
        close();
        onSelect(row.id);
      },
      mouseover: () => setOpen(hasMouse()),
      mouseout: close,
      // The long press. The card stays until the next touch of the map or the card of another vehicle.
      contextmenu: () => {
        map.fire("cardopen");
        setOpen(true);
        map.once("click dragstart cardopen", close);
      },
    };
  }, [map, onSelect, row.id]);
  return (
    <Marker ref={marker} position={start} icon={icon} zIndexOffset={selected ? 1000 : state === "sos" ? 900 : 0} eventHandlers={handlers}>
      {selected && (
        <Tooltip key="state" permanent direction="bottom" offset={[0, 26]} opacity={1} className="fp-marker__label">
          <span className="fp-marker__state fp-glass" ref={liquidGlass}>
            <VehicleMapState state={state} label={state === "normal" ? movementText(row) : undefined} />
          </span>
        </Tooltip>
      )}
      {named && !open && (
        <Tooltip key="plate" permanent direction="right" offset={[20, 0]} opacity={1} className="fp-marker__label">
          <span className="fp-marker__plate">{row.plate}</span>
        </Tooltip>
      )}
      {open && !selected && (
        <Tooltip key="card" permanent direction="center" opacity={1} className="fp-marker__label">
          <VehicleCard row={row} state={state} />
        </Tooltip>
      )}
    </Marker>
  );
});
