import { useEffect, useRef } from "react";
import { useMap } from "react-leaflet";
import { liquidGlass } from "@fleetpulse/ui";
import { useTexts } from "../shared/language";
import type { LiveTrip } from "../trips/LiveTrip";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { BaseMap } from "./BaseMap";
import { FollowVehicle } from "./FollowVehicle";
import type { Line } from "./lines";
import { liveMap, markerState } from "./liveMap";
import { barHeight, sheetHeight } from "./placeCard";
import { MAP_TEXTS } from "./texts";
import { TripLine } from "./TripLine";
import { VehicleMarker } from "./VehicleMarker";

const QUITO: [number, number] = [-0.18, -78.47];
const NO_SELECT = () => {};

type PlacedRow = VehicleRow & { position: [number, number] };

export interface LiveMapViewProps {
  accessToken: string;
  /** The trips of now, by vehicle, for the cards of the markers. */
  trips?: Map<string, LiveTrip>;
  rows: VehicleRow[];
  connected: boolean;
  /** The vehicle whose panel is open, if any. */
  selectedId?: string | null;
  onSelect?: (id: string) => void;
  /** Planned line of the trip that the selected vehicle does now (FTW-333). */
  route?: Line;
  /** The same line with more points. It comes later. */
  detail?: Line;
  /** Pixels at the right of the map under the vehicle panel. */
  covered?: number;
}

/** Shows every vehicle once, when the first positions arrive (FTW-236). */
function FitVehicles({ rows }: { rows: PlacedRow[] }) {
  const map = useMap();
  const done = useRef(false);
  useEffect(() => {
    liveMap.current = map;
    return () => void Object.assign(liveMap, { current: null, placed: false });
  }, [map]);
  useEffect(() => {
    if (done.current || rows.length === 0) return;
    done.current = true;
    map.fitBounds(rows.map((row) => row.position), {
      paddingTopLeft: [56, 56 + barHeight(map)],
      paddingBottomRight: [56, 56 + sheetHeight()],
      maxZoom: 14,
      animate: false,
    });
    liveMap.placed = true;
  }, [map, rows]);
  return null;
}

// View: one marker per vehicle that has reported; its state is shown with icon and text (FTW-65, NFR-05).
export function LiveMapView({ accessToken, trips, rows, connected, selectedId = null, onSelect = NO_SELECT, route, detail, covered = 0 }: LiveMapViewProps) {
  const t = useTexts(MAP_TEXTS);
  const placed = rows.filter((row): row is PlacedRow => row.position !== null);
  const selected = placed.find((row) => row.id === selectedId) ?? null;
  return (
    <section className="fp-map" aria-label={t.liveMap}>
      <p className={`fp-map__status fp-glass${connected ? " fp-map__status--live" : ""}`} role="status" ref={liquidGlass}>
        {connected ? t.live : t.reconnecting}
      </p>
      <BaseMap center={QUITO} zoom={12}>
        <FitVehicles rows={placed} />
        {selected && route && <TripLine line={detail ?? route} status="ACTIVE" position={selected.position} />}
        {placed.map((row) => (
          <VehicleMarker
            key={row.id}
            accessToken={accessToken}
            row={row}
            state={markerState(row)}
            trip={trips?.get(row.id)}
            selected={row === selected}
            onSelect={onSelect}
          />
        ))}
        {selected && <FollowVehicle key={selected.id} position={selected.position} recordedAt={selected.recordedAt} route={route} covered={covered} />}
      </BaseMap>
    </section>
  );
}
