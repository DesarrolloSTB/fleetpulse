import "leaflet/dist/leaflet.css";
import { divIcon, type Marker as LeafletMarker } from "leaflet";
import { useMemo, useRef, useState } from "react";
import { MapContainer, Marker, Polyline, TileLayer } from "react-leaflet";
import { cutAt, routePin, useSlide, vehiclePin, type Line } from "@fleetpulse/ui";
import { MapMovement } from "./MapMovement";
import { signalOf } from "./signal";
import { pageTexts } from "./texts";
import type { Track } from "./useTrack";

const START = divIcon(routePin("A"));
const END = divIcon(routePin("B"));
const DELIVERED = divIcon(routePin("B", "✓"));

function Vehicle({ track, at }: { track: Track; at: [number, number] }) {
  const marker = useRef<LeafletMarker>(null);
  // Only the first place: useSlide moves the marker from there.
  const [start] = useState(at);
  useSlide(marker, at, track.live?.recordedAt);
  const { state } = signalOf(track.live);
  const sos = Boolean(track.details?.sosAt);
  const type = track.vehicleType ?? "CAR";
  const icon = useMemo(() => divIcon(vehiclePin(type, sos ? "sos" : state)), [type, state, sos]);
  return <Marker ref={marker} position={start} icon={icon} title={track.plate} alt={track.plate} zIndexOffset={1000} />;
}

/** The planned route: strong where the vehicle passed, light in the rest, and with dots before the start. */
function Route({ route, at, step }: { route: Line; at?: [number, number]; step: number }) {
  const t = pageTexts();
  const { done, rest } = step === 3 ? { done: route, rest: [] } : at ? cutAt(route, at) : { done: [], rest: route };
  return (
    <>
      {/* Leaflet reads the class only once. */}
      <Polyline key={step === 0 ? "plan" : "rest"} positions={rest} className={step === 0 ? "track-line--plan" : "track-line--rest"} weight={6} />
      <Polyline positions={done} className="track-line--done" weight={6} />
      <Marker position={route[0]!} icon={START} alt={t.start} interactive={false} />
      <Marker position={route.at(-1)!} icon={step === 3 ? DELIVERED : END} alt={t.destination} interactive={false} />
    </>
  );
}

export interface TrackMapProps {
  track: Track;
  /** Where the vehicle is, only while the link can show it. */
  at?: [number, number];
  route: Line;
  /** Where the vehicle really passed: only a private link has it. */
  way: Line;
  step?: number;
}

/** The map of the link: the route of a trip, and the vehicle while it is on the way. */
export function TrackMap({ track, at, route, way, step }: TrackMapProps) {
  return (
    <MapContainer center={at ?? route[0]} zoom={15} zoomSnap={0.25} zoomControl={false} className="fp-map track-map">
      <TileLayer
        attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
        url="https://tile.openstreetmap.org/{z}/{x}/{y}.png"
      />
      {step !== undefined && route.length > 1 && <Route route={route} at={track.details ? undefined : at} step={step} />}
      {track.details && <Polyline positions={way} className="track-line--done" weight={6} />}
      {at && <Vehicle track={track} at={at} />}
      <MapMovement at={at} recordedAt={track.live?.recordedAt} route={route} near={step === 2} />
    </MapContainer>
  );
}
