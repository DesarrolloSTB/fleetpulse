import { useEffect, useState } from "react";
import type { components } from "@fleetpulse/api-contract";
import { StatusBadge, Wordmark } from "@fleetpulse/ui";
import { latLng } from "leaflet";
import { Steps } from "./Steps";
import { useRouteStreets, useVehicleStreet } from "./streets";
import { TrackMap, type RouteLine } from "./TrackMap";

// The customer link has no login: polling the public endpoint is enough (FTW-62).
export const POLL_MS = 5000;
const NEAR_METERS = 1000;

type Track = components["schemas"]["PublicTrack"];
type LineString = components["schemas"]["LineString"];

// core-api decides the status (FTW-195); this page only shows it.
const SIGNAL = {
  ONLINE: { state: "normal", badge: "online", label: "Live" },
  PARKED: { state: "parked", badge: "parked", label: undefined },
  TRACKING_STOPPED: { state: "stopped", badge: "stopped", label: undefined },
  NO_SIGNAL: { state: "no-signal", badge: "offline", label: undefined },
} as const;

const TITLES = {
  PLANNED: "Your delivery has not started yet",
  ACTIVE: "Your delivery is on the way",
  ARRIVED: "Your delivery has arrived",
  ENDED: "Tracking",
};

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
  const token = location.pathname.split("/").filter(Boolean).pop() ?? "";
  const [track, setTrack] = useState<Track>();
  const [error, setError] = useState<string>();
  const [route, setRoute] = useState<RouteLine>([]);

  useEffect(() => {
    if (!token) return;
    const load = async () => {
      try {
        const res = await fetch(`/api/public/track/${encodeURIComponent(token)}`);
        if (res.ok) {
          const next: Track = await res.json();
          setTrack(next);
          setError(undefined);
          // Delivered: nothing else changes.
          if (next.tripStatus === "ARRIVED") clearInterval(timer);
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

  const live = !trip || activeTrip ? track?.live : undefined;
  const at: [number, number] | undefined = live && [live.lat, live.lon];
  const street = useVehicleStreet(token, live !== undefined);
  const ends = useRouteStreets(token, activeTrip);

  if (!token) {
    return (
      <main>
        <section className="track-card">
          <p role="alert">Open the tracking link you received.</p>
        </section>
      </main>
    );
  }
  const signal = live?.status && Object.hasOwn(SIGNAL, live.status) ? SIGNAL[live.status] : SIGNAL.NO_SIGNAL;
  const reports = signal.state === "normal" || signal.state === "parked";
  const place = [street, reports && `${Math.round(live?.speed ?? 0)} km/h`].filter(Boolean).join(" · ");
  const destination = route.at(-1);
  const near = at && destination && latLng(at).distanceTo(destination) < NEAR_METERS;
  const step = trip?.tripStatus === "ARRIVED" ? 3 : !activeTrip ? -1 : !at ? 0 : near ? 2 : 1;
  const title = trip ? (near ? "Your delivery is near you" : TITLES[trip.tripStatus ?? "ENDED"]) : track?.plate ? `Vehicle ${track.plate}` : "Tracking";

  return (
    <main>
      <section className="track-card">
        <header>
          <Wordmark />
          {live && <StatusBadge status={signal.badge} label={signal.label} />}
        </header>
        <div role="status">
          <h1>{title}</h1>
        </div>
        {error && <p role="alert">{error}</p>}
        {trip && (
          <Steps
            now={step}
            steps={[
              { title: "Left the origin", text: ends.origin },
              { title: "On the way", text: step === 1 ? place : undefined },
              { title: "Near you", text: step === 2 ? place : step < 2 ? "Less than 1 km away" : undefined },
              { title: "Delivered", text: ends.destination },
            ]}
          />
        )}
        {track && !trip && <p>{live ? place : "Waiting for the first position…"}</p>}
      </section>
      {track && at && (
        <TrackMap
          at={at}
          recordedAt={live?.recordedAt}
          plate={track.plate ?? "Vehicle"}
          type={track.vehicleType ?? "CAR"}
          state={signal.state}
          route={activeTrip ? route : []}
        />
      )}
    </main>
  );
}
