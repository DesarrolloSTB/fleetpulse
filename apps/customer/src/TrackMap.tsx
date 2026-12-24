import "leaflet/dist/leaflet.css";
import { useEffect } from "react";
import { CircleMarker, MapContainer, Polyline, TileLayer, Tooltip, useMap } from "react-leaflet";
import { VehicleMapState, type MapState } from "@fleetpulse/ui";

const STOPPED_COLOR = "var(--color-map-stopped)";

/** [lat, lon] of the planned route; empty when the route could not be read. */
export type RouteLine = [number, number][];

// Keeps the vehicle in view when it moves.
function Follow({ at }: { at: [number, number] }) {
  const map = useMap();
  useEffect(() => {
    map.panTo(at);
  }, [map, at[0], at[1]]);
  return null;
}

interface TrackMapProps {
  at: [number, number];
  plate: string;
  state: MapState;
  route: RouteLine;
}

// Live map of the customer link: the vehicle and, for an active trip, its planned route.
export function TrackMap({ at, plate, state, route }: TrackMapProps) {
  return (
    <MapContainer center={at} zoom={15} style={{ height: "70vh" }}>
      <TileLayer
        attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
        url="https://tile.openstreetmap.org/{z}/{x}/{y}.png"
      />
      {route.length > 0 && <Polyline positions={route} pathOptions={{ color: "var(--color-brand-primary)" }} />}
      <CircleMarker center={at} radius={10} pathOptions={{ color: state === "stopped" ? STOPPED_COLOR : "#3388ff" }}>
        <Tooltip permanent>
          <VehicleMapState state={state} label={plate} />
        </Tooltip>
      </CircleMarker>
      <Follow at={at} />
    </MapContainer>
  );
}
