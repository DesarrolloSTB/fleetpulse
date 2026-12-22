import "leaflet/dist/leaflet.css";
import { useEffect, useState } from "react";
import { CircleMarker, MapContainer, TileLayer, Tooltip, useMap } from "react-leaflet";
import type { components } from "@fleetpulse/api-contract";
import { VehicleMapState } from "@fleetpulse/ui";

// The customer link has no login: polling the public endpoint is enough (FTW-62).
export const POLL_MS = 5000;

type Track = components["schemas"]["PublicTrack"];

// core-api decides the status (FTW-195); this page only shows it.
const SIGNAL = {
  ONLINE: { text: "Online", state: "normal" },
  PARKED: { text: "Parked", state: "parked" },
  TRACKING_STOPPED: { text: "Tracking stopped", state: "stopped" },
  NO_SIGNAL: { text: "No signal", state: "no-signal" },
} as const;

const MESSAGES: Record<number, string> = {
  404: "This tracking link does not exist.",
  410: "This tracking link is no longer available.",
};

// Keeps the vehicle in view when it moves.
function Follow({ at }: { at: [number, number] }) {
  const map = useMap();
  useEffect(() => {
    map.panTo(at);
  }, [map, at[0], at[1]]);
  return null;
}

// The link is /track/<token>: the token is the last part of the path.
export function App({ apiBaseUrl = "/api" }: { apiBaseUrl?: string }) {
  const token = location.pathname.split("/").filter(Boolean).pop();
  const [track, setTrack] = useState<Track>();
  const [error, setError] = useState<string>();

  useEffect(() => {
    if (!token) return;
    const load = async () => {
      try {
        const res = await fetch(`${apiBaseUrl.replace(/\/+$/, "")}/public/track/${encodeURIComponent(token)}`);
        if (res.ok) {
          setTrack(await res.json());
          setError(undefined);
        } else if (MESSAGES[res.status]) {
          setTrack(undefined);
          setError(MESSAGES[res.status]);
          clearInterval(timer);
        } else {
          setError("Could not load the vehicle. Retrying…");
        }
      } catch {
        setError("No connection. Retrying…");
      }
    };
    const timer = setInterval(load, POLL_MS);
    void load();
    return () => clearInterval(timer);
  }, [token]);

  if (!token) return <main><p role="alert">Open the tracking link you received.</p></main>;
  const live = track?.live;
  const signal = live?.status && Object.hasOwn(SIGNAL, live.status) ? SIGNAL[live.status] : SIGNAL.NO_SIGNAL;
  const at: [number, number] | undefined = live && [live.lat, live.lon];

  return (
    <main>
      <h1>{track ? `Vehicle ${track.plate}` : "FleetPulse tracking"}</h1>
      {error && <p role="alert">{error}</p>}
      {track && !at && <p>Waiting for the first position…</p>}
      {live && (
        <p role="status">
          {signal.text}{signal.state === "stopped" && live.stoppedAt && ` · ${new Date(live.stoppedAt).toLocaleString()}`}
          {" · "}{Math.round(live.speed ?? 0)} km/h · Last position · {new Date(live.recordedAt).toLocaleString()}
        </p>
      )}
      {track && at && (
        <MapContainer center={at} zoom={15} style={{ height: "70vh" }}>
          <TileLayer
            attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
            url="https://tile.openstreetmap.org/{z}/{x}/{y}.png"
          />
          <CircleMarker center={at} radius={10} pathOptions={{ color: signal.state === "stopped" ? "var(--color-map-stopped)" : "#3388ff" }}>
            <Tooltip permanent>
              <VehicleMapState state={signal.state} label={track.plate} />
            </Tooltip>
          </CircleMarker>
          <Follow at={at} />
        </MapContainer>
      )}
    </main>
  );
}
