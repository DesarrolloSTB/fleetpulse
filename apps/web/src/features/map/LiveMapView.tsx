import "leaflet/dist/leaflet.css";
import { useEffect } from "react";
import { MapContainer, TileLayer, useMap } from "react-leaflet";
import { MapLegend, type MapState, type Status } from "@fleetpulse/ui";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { VehicleMarker } from "./VehicleMarker";

const QUITO: [number, number] = [-0.18, -78.47];
const NO_SELECT = () => {};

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

/** Moves the map to the selected vehicle only when its coordinates change (FTW-178, FTW-223). */
function CenterOn({ position }: { position: [number, number] | null }) {
  const map = useMap();
  const lat = position?.[0];
  const lng = position?.[1];
  useEffect(() => {
    if (lat !== undefined && lng !== undefined) map.setView([lat, lng]);
  }, [map, lat, lng]);
  return null;
}

// View: one marker per vehicle that has reported; its state is shown with icon and text (FTW-65, NFR-05).
export function LiveMapView({ rows, connected, selectedId = null, onSelect = NO_SELECT }: LiveMapViewProps) {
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
        {placed.map((row) => (
          <VehicleMarker key={row.id} row={row} state={markerState(row.status)} onSelect={onSelect} />
        ))}
      </MapContainer>
      <MapLegend headingLevel="h3" />
    </section>
  );
}
