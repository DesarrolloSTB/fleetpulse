import { useLayoutEffect, useRef } from "react";
import { useMap } from "react-leaflet";
import { liquidGlass, VehicleMapState, type MapState } from "@fleetpulse/ui";
import type { PlaceAddress } from "../../services/addressService";
import { useLanguage } from "../shared/language";
import { LiveTripLine, type LiveTrip } from "../trips/LiveTrip";
import { VEHICLE_TEXTS } from "../vehicles/texts";
import { lastPosition, movementText, reportsNow, type VehicleRow } from "../vehicles/vehicleRow";
import { freeArea, placeCard } from "./placeCard";
import { batteryTone, movementTime } from "./rowFacts";
import { SpeedRing } from "./SpeedRing";
import { MAP_TEXTS } from "./texts";
import { AddressBlock } from "./VehicleAddress";

interface VehicleCardProps {
  row: VehicleRow & { position: [number, number] };
  state: MapState;
  address?: PlaceAddress;
  trip?: LiveTrip;
}

/** What the map shows of the vehicle under the mouse, or under a finger that stays on it: a drop of glass that comes out of its marker (FTW-243). It says who it is, where it is and where it goes; the battery only with a problem (FTW-366). */
export function VehicleCard({ row, state, address, trip }: VehicleCardProps) {
  const [language] = useLanguage();
  const t = MAP_TEXTS[language];
  const power = batteryTone(row.battery, VEHICLE_TEXTS[language].noPower);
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
      {address && <AddressBlock address={address} />}
      <span className="fp-marker__fact fp-marker__now">
        <VehicleMapState state={state} label={state === "normal" ? movementText(row, language) : undefined} language={language} />
        <b>{row.stoppedAt ?? movementTime(row, language) ?? lastPosition(row, language)}</b>
      </span>
      {trip && <LiveTripLine trip={trip} position={row.position} />}
      {(power === "warning" || power === "danger") && (
        <span className={`fp-marker__fact fp-marker__fact--${power}`}>
          {t.battery} <b>{row.battery}</b>
        </span>
      )}
    </span>
  );
}
