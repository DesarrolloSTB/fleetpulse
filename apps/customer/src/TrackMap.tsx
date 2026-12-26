import "leaflet/dist/leaflet.css";
import { DomEvent, type CircleMarker as LeafletCircle } from "leaflet";
import { useEffect, useRef, useState } from "react";
import { CircleMarker, MapContainer, Polyline, TileLayer, Tooltip, useMap, useMapEvent } from "react-leaflet";
import { GlassPicker, VehicleMapState, stepTime, useSlide, type MapState } from "@fleetpulse/ui";

const STOPPED_COLOR = "var(--color-map-stopped)";
const SHORT_MS = 250;

/** [lat, lon] of the planned route; empty when the route could not be read. */
export type RouteLine = [number, number][];

const MOVEMENT = [
  { value: "free", label: "Free map" },
  { value: "follow", label: "Follow vehicle" },
];

/** Keeps the vehicle in view when it moves, until the customer drags the map. */
function Follow({ at: [lat, lng], recordedAt }: Pick<TrackMapProps, "at" | "recordedAt">) {
  const map = useMap();
  const [following, setFollowing] = useState(true);
  const [step] = useState(stepTime);
  useMapEvent("dragstart", () => setFollowing(false));
  useEffect(() => {
    const passed = step([lat, lng], recordedAt);
    // The same time as the vehicle: it stays in its place on the screen and the map moves under it.
    if (following) map.panTo([lat, lng], { animate: true, duration: (passed || SHORT_MS) / 1000, easeLinearity: 1 });
  }, [map, following, step, lat, lng, recordedAt]);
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
  recordedAt?: string;
  plate: string;
  state: MapState;
  route: RouteLine;
}

// Live map of the customer link: the vehicle and, for an active trip, its planned route.
export function TrackMap({ at, recordedAt, plate, state, route }: TrackMapProps) {
  const vehicle = useRef<LeafletCircle>(null);
  // Only the first place: useSlide moves the circle from there.
  const [start] = useState(at);
  useSlide(vehicle, at, recordedAt);
  return (
    <MapContainer center={start} zoom={15} zoomControl={false} className="track-map">
      <TileLayer
        attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
        url="https://tile.openstreetmap.org/{z}/{x}/{y}.png"
      />
      {route.length > 0 && <Polyline positions={route} pathOptions={{ color: "var(--color-brand-primary)" }} />}
      <CircleMarker ref={vehicle} center={start} radius={10} pathOptions={{ color: state === "stopped" ? STOPPED_COLOR : "#3388ff" }}>
        <Tooltip permanent>
          <VehicleMapState state={state} label={plate} />
        </Tooltip>
      </CircleMarker>
      <Follow at={at} recordedAt={recordedAt} />
    </MapContainer>
  );
}
