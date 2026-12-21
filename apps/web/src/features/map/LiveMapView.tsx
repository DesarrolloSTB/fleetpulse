import "leaflet/dist/leaflet.css";
import { useEffect } from "react";
import { CircleMarker, MapContainer, TileLayer, Tooltip, useMap } from "react-leaflet";
import { MapLegend, VehicleMapState, type MapState, type Status } from "@fleetpulse/ui";
import type { VehicleRow } from "../vehicles/vehicleRow";

const QUITO: [number, number] = [-0.18, -78.47];

const markerState = (status: Status): MapState =>
  status === "online" ? "normal" : status === "parked" || status === "stopped" ? status : "no-signal";

type PlacedRow = VehicleRow & { position: [number, number] };

export interface LiveMapViewProps {
  rows: VehicleRow[];
  connected: boolean;
  /** The vehicle whose panel is open, if any. */
  selectedId?: string | null;
  onSelect?: (id: string) => void;
}

/** Moves the map to the selected vehicle (FTW-178). */
function CenterOn({ position }: { position: [number, number] | null }) {
  const map = useMap();
  useEffect(() => {
    if (position !== null) map.setView(position);
  }, [map, position]);
  return null;
}

// View: one marker per vehicle that has reported; its state is shown with icon and text (FTW-65, NFR-05).
export function LiveMapView({ rows, connected, selectedId = null, onSelect }: LiveMapViewProps) {
  const placed = rows.filter((row): row is PlacedRow => row.position !== null);
  const selected = placed.find((row) => row.id === selectedId) ?? null;
  return (
    <section className="fp-map" aria-label="Live map">
      <p className={connected ? "fp-map__status fp-map__status--live" : "fp-map__status"} role="status">{connected ? "Live" : "Reconnecting… positions refresh every 15 s"}</p>
      <MapContainer center={placed[0]?.position ?? QUITO} zoom={12} className="fp-map__canvas">
        <TileLayer
          attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
          url="https://tile.openstreetmap.org/{z}/{x}/{y}.png"
        />
        <CenterOn position={selected?.position ?? null} />
        {placed.map((row) => {
          const state = markerState(row.status);
          return (
            <CircleMarker
              key={row.id}
              center={row.position}
              radius={8}
              className={`fp-marker fp-marker--${state}`}
              eventHandlers={{ click: () => onSelect?.(row.id) }}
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
        })}
      </MapContainer>
      <MapLegend headingLevel="h3" />
    </section>
  );
}
