import "leaflet/dist/leaflet.css";
import { divIcon, DomEvent, type Marker as LeafletMarker } from "leaflet";
import { useEffect, useMemo, useRef, useState } from "react";
import { CircleMarker, MapContainer, Marker, Polyline, TileLayer, useMap, useMapEvent } from "react-leaflet";
import { GlassPicker, stepTime, useMapSlide, useSlide, vehiclePin, type MapState, type VehicleType } from "@fleetpulse/ui";

const ROUTE_COLOR = "var(--color-brand-primary)";
const SHORT_MS = 250;

/** [lat, lon] of the planned route; empty when the route could not be read. */
export type RouteLine = [number, number][];

const MOVEMENT = [
  { value: "free", label: "Free map" },
  { value: "follow", label: "Follow vehicle" },
];

/** Leaflet only hears the window: on a phone the card under the map changes its size too. */
function KeepSize() {
  const map = useMap();
  useEffect(() => {
    const observer = new ResizeObserver(() => map.invalidateSize());
    observer.observe(map.getContainer());
    return () => observer.disconnect();
  }, [map]);
  return null;
}

/** Keeps the vehicle in view when it moves, until the customer drags the map. */
function Follow({ at: [lat, lng], recordedAt }: Pick<TrackMapProps, "at" | "recordedAt">) {
  const map = useMap();
  const [following, setFollowing] = useState(true);
  const [step] = useState(stepTime);
  const slideTo = useMapSlide(map);
  useMapEvent("dragstart", () => setFollowing(false));
  useEffect(() => {
    const passed = step([lat, lng], recordedAt);
    // The same time as the vehicle: it stays in its place on the screen and the map moves under it.
    if (following) slideTo([lat, lng], passed || SHORT_MS);
  }, [slideTo, following, step, lat, lng, recordedAt]);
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
  type: VehicleType;
  state: MapState;
  route: RouteLine;
}

// Live map of the customer link: the vehicle and, for an active trip, its planned route and its destination.
export function TrackMap({ at, recordedAt, plate, type, state, route }: TrackMapProps) {
  const vehicle = useRef<LeafletMarker>(null);
  // Only the first place: useSlide moves the marker from there.
  const [start] = useState(at);
  useSlide(vehicle, at, recordedAt);
  const icon = useMemo(() => divIcon(vehiclePin(type, state)), [type, state]);
  const destination = route.at(-1);
  return (
    <MapContainer center={start} zoom={15} zoomControl={false} className="track-map">
      <TileLayer
        attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
        url="https://tile.openstreetmap.org/{z}/{x}/{y}.png"
      />
      {route.length > 0 && <Polyline positions={route} pathOptions={{ color: ROUTE_COLOR, weight: 5 }} />}
      {destination && (
        <CircleMarker center={destination} radius={7} pathOptions={{ color: ROUTE_COLOR, weight: 5, fillColor: "#fff", fillOpacity: 1 }} />
      )}
      <Marker ref={vehicle} position={start} icon={icon} title={plate} alt={plate} />
      <KeepSize />
      <Follow at={at} recordedAt={recordedAt} />
    </MapContainer>
  );
}
