import type { ReactNode } from "react";
import { distanceMeters, Loader, MapSheet, usePhone, Wordmark } from "@fleetpulse/ui";
import { useTripEnds, useVehiclePlace } from "./places";
import { TrackCard } from "./TrackCard";
import { TrackMap } from "./TrackMap";
import { useTrack } from "./useTrack";

const NEAR_METERS = 1000;

/** The whole page, when there is no map to show. */
const Notice = ({ title, children }: { title: string; children: ReactNode }) => (
  <main className="track-notice" role="alert">
    <Wordmark />
    <h1>{title}</h1>
    <p>{children}</p>
  </main>
);

// The link is /track/<token>: the token is the last part of the path.
export function App() {
  const token = location.pathname.split("/").filter(Boolean).pop() ?? "";
  const phone = usePhone();
  const { track, route, problem } = useTrack(token);
  const trip = track?.kind === "TRIP" ? track.tripStatus : undefined;
  // The customer never sees the vehicle outside their trip, whatever the server says (FTW-341).
  const live = !trip || trip === "ACTIVE" ? track?.live : undefined;
  const place = useVehiclePlace(token, live !== undefined);
  const ends = useTripEnds(token, trip);

  if (!token) return <Notice title="Open your tracking link">It is in the message that you received.</Notice>;
  if (problem === "ended") return <Notice title="This link has ended">Ask for a new one to the person who sent it.</Notice>;
  if (problem === "unknown") return <Notice title="This link does not exist">Check that you copied all of it.</Notice>;
  if (!track) {
    return problem ? (
      <Notice title="Could not open the link">Retrying…</Notice>
    ) : (
      <main className="track-notice">
        <Loader label="Opening the map…" />
      </main>
    );
  }

  const at: [number, number] | undefined = live && [live.lat, live.lon];
  const [lat, lon] = route.at(-1) ?? [];
  const near = at && lat !== undefined && lon !== undefined && distanceMeters(at, { lat, lon }) < NEAR_METERS;
  const step = !trip ? undefined : trip === "ARRIVED" ? 3 : trip !== "ACTIVE" ? 0 : near ? 2 : 1;
  const map = (at || route.length > 0) && <TrackMap track={track} at={at} route={route} step={step} />;
  const card = <TrackCard track={track} step={step} live={live} place={place} ends={ends} problem={problem} />;

  if (phone) {
    return (
      <main className="fp-under-sheet">
        <MapSheet label="Tracking" view={String(step)} map={map}>
          {card}
        </MapSheet>
      </main>
    );
  }
  return (
    <main>
      {map}
      <section className="track-card" aria-label="Tracking">
        {card}
      </section>
    </main>
  );
}
