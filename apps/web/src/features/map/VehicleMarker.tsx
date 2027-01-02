import { divIcon, type Marker as LeafletMarker } from "leaflet";
import { memo, useEffect, useMemo, useRef, useState } from "react";
import { Marker, Tooltip, useMap } from "react-leaflet";
import { VehicleMapState, type MapState, liquidGlass, useSlide, vehiclePin } from "@fleetpulse/ui";
import pinIcon from "../../assets/pin.svg";
import { addressLines } from "../shared/format";
import { useLanguage } from "../shared/language";
import type { LiveTrip } from "../trips/LiveTrip";
import { movementText, movingSpeed, type VehicleRow } from "../vehicles/vehicleRow";
import { OPEN_VEHICLE, useVehicleAddress } from "./useVehicleAddress";
import { VehicleCard } from "./VehicleCard";

export interface VehicleMarkerProps {
  accessToken: string;
  row: VehicleRow & { position: [number, number] };
  state: MapState;
  /** The trip that it does now, if any. */
  trip?: LiveTrip;
  selected: boolean;
  /** Its plate is always beside it. */
  named?: boolean;
  onSelect: (id: string) => void;
}

/** False on a phone: its browser also sends mouse events after a tap. */
const hasMouse = () => window.matchMedia("(hover: hover) and (pointer: fine)").matches;

/** One marker: the mouse over it, or a long press on a phone, opens its card; a click selects it and leaves its street on the map, or its problem (FTW-240, FTW-366). It renders again only when its own row changes (FTW-223). */
export const VehicleMarker = memo(function VehicleMarker({ accessToken, row, state, trip, selected, named = false, onSelect }: VehicleMarkerProps) {
  const [language] = useLanguage();
  const icon = useMemo(() => divIcon(vehiclePin(row.type, state, selected)), [row.type, state, selected]);
  const map = useMap();
  const marker = useRef<LeafletMarker>(null);
  // Only the first place: useSlide moves the marker from there.
  const [start] = useState(row.position);
  useSlide(marker, row.position, row.recordedAt);
  // An SOS keeps its own symbol.
  const kmh = state === "normal" ? movingSpeed(row) : undefined;
  useEffect(() => {
    // Not a new icon: it would start the waves of the marker again with each location.
    const corner = marker.current?.getElement()?.querySelector(".fp-pin__state");
    if (kmh === undefined) corner?.removeAttribute("data-speed");
    else corner?.setAttribute("data-speed", String(kmh));
  }, [icon, kmh]);
  const [open, setOpen] = useState(false);
  // Here and not in the label: the map places a label again only when its marker renders.
  const address = useVehicleAddress(accessToken, row, OPEN_VEHICLE, selected || open);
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
            {address && (state === "normal" || state === "parked") ? (
              <span className="fp-street">
                <span className="fp-icon" style={{ maskImage: `url("${pinIcon}")` }} aria-hidden="true" />
                <span>{addressLines(address, language)[0]}</span>
              </span>
            ) : (
              <VehicleMapState state={state} label={state === "normal" ? movementText(row, language) : undefined} language={language} />
            )}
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
          <VehicleCard row={row} state={state} address={address} trip={trip} />
        </Tooltip>
      )}
    </Marker>
  );
});
