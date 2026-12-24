import "leaflet/dist/leaflet.css";
import { DomEvent } from "leaflet";
import { useEffect, useState } from "react";
import { CircleMarker, MapContainer, Polyline, TileLayer, Tooltip, useMap, useMapEvent } from "react-leaflet";
import { GlassPicker, VehicleMapState, type MapState } from "@fleetpulse/ui";

const STOPPED_COLOR = "var(--color-map-stopped)";

/** [lat, lon] of the planned route; empty when the route could not be read. */
export type RouteLine = [number, number][];

const MOVEMENT = [
  { value: "free", label: "Free map" },
  { value: "follow", label: "Follow vehicle" },
];

/** Keeps the vehicle in view when it moves, until the customer drags the map. */
function Follow({ at: [lat, lng] }: { at: [number, number] }) {
  const map = useMap();
  const [following, setFollowing] = useState(true);
  useMapEvent("dragstart", () => setFollowing(false));
  useEffect(() => {
    if (following) map.panTo([lat, lng]);
  }, [map, following, lat, lng]);
  return (
    // Without this, a drag of the glass also drags the map.
    <div className="track-follow" ref={(element) => void (element && DomEvent.disableClickPropagation(element))}>
      <GlassPicker
        label="Map movement"
        options={MOVEMENT}
        value={following ? "follow" : "free"}
        onChange={(value) => setFollowing(value === "follow")}
      />
    </div>
  );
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
    <MapContainer center={at} zoom={15} zoomControl={false} className="track-map">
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
