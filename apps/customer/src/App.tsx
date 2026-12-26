import { useEffect, useState } from "react";
import type { components } from "@fleetpulse/api-contract";
import { liquidGlass, timeAgo, timeLabel, Wordmark } from "@fleetpulse/ui";
import { TrackMap, type RouteLine } from "./TrackMap";

// The customer link has no login: polling the public endpoint is enough (FTW-62).
export const POLL_MS = 5000;

type Track = components["schemas"]["PublicTrack"];
type LineString = components["schemas"]["LineString"];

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

/** GeoJSON LineString is [lon, lat]; Leaflet takes [lat, lon]. */
function toRoute(geometry: LineString | undefined): RouteLine {
  return (geometry?.coordinates ?? []).flatMap(([lon, lat]) =>
    lon === undefined || lat === undefined ? [] : [[lat, lon] as [number, number]],
  );
}

// The link is /track/<token>: the token is the last part of the path.
export function App() {
  const token = location.pathname.split("/").filter(Boolean).pop();
  const [track, setTrack] = useState<Track>();
  const [error, setError] = useState<string>();
  const [route, setRoute] = useState<RouteLine>([]);

  useEffect(() => {
    if (!token) return;
    const load = async () => {
      try {
        const res = await fetch(`/api/public/track/${encodeURIComponent(token)}`);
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

  const trip = track?.kind === "TRIP" ? track : null;
  const activeTrip = trip?.tripStatus === "ACTIVE";

  // The planned route is read each time a route of the customer starts; a failure leaves the vehicle on screen.
  useEffect(() => {
    if (!token || !activeTrip) return;
    fetch(`/api/public/track/${encodeURIComponent(token)}/route`)
      .then((res) => (res.ok ? res.json() : undefined))
      .then((geometry?: LineString) => setRoute(toRoute(geometry)))
      .catch(() => undefined);
    return () => setRoute([]);
  }, [token, activeTrip]);

  if (!token) {
    return (
      <main>
        <section className="track-card fp-glass" ref={liquidGlass}>
          <p role="alert">Open the tracking link you received.</p>
        </section>
      </main>
    );
  }
  const live = track?.live;
  const signal = live?.status && Object.hasOwn(SIGNAL, live.status) ? SIGNAL[live.status] : SIGNAL.NO_SIGNAL;
  const reports = signal.state === "normal" || signal.state === "parked";
  const at: [number, number] | undefined = live && [live.lat, live.lon];
  const planned = trip?.tripStatus === "PLANNED";
  const arrived = trip?.tripStatus === "ARRIVED";
  const waiting = track && !at && (!trip || activeTrip);

  return (
    <main>
      <section className="track-card fp-glass" ref={liquidGlass}>
        <Wordmark />
        <h1>{track?.plate ? `Vehicle ${track.plate}` : "Tracking"}</h1>
        {error && <p role="alert">{error}</p>}
        {planned && <p role="status">The trip has not started yet</p>}
        {arrived && trip && (
          <p role="status">
            Arrived{trip.arrivedAt && ` · ${timeLabel(trip.arrivedAt)}`}
          </p>
        )}
        {waiting && <p>Waiting for the first position…</p>}
        {live && (!trip || activeTrip) && (
          <p role="status">
            {signal.text}{signal.state === "stopped" && live.stoppedAt && ` · ${timeLabel(live.stoppedAt)}`}
            {" · "}{!reports && "Last "}{Math.round(live.speed ?? 0)} km/h · Last position · {timeAgo(live.recordedAt)} ({timeLabel(live.recordedAt)})
          </p>
        )}
      </section>
      {track && at && (!trip || activeTrip) && (
        <TrackMap at={at} recordedAt={live?.recordedAt} plate={track.plate ?? "Vehicle"} type={track.vehicleType ?? "CAR"} state={signal.state} route={activeTrip ? route : []} />
      )}
    </main>
  );
}
