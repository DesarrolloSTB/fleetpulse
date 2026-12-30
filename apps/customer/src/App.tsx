import { distanceMeters, Loader, MapSheet, usePhone, Wordmark } from "@fleetpulse/ui";
import { useTripEnds, useVehiclePlace } from "./places";
import { PrivateCard } from "./PrivateCard";
import { SosBand } from "./SosBand";
import { TrackCard } from "./TrackCard";
import { TrackMap } from "./TrackMap";
import { pageTexts } from "./texts";
import { tripOf, useTrack } from "./useTrack";

const NEAR_METERS = 1000;

/** The whole page, when there is no map to show. */
const Notice = ({ text: [title, detail] }: { text: string[] }) => (
  <main>
    <div className="track-notice" role="alert">
      <Wordmark />
      <h1>{title}</h1>
      <p>{detail}</p>
    </div>
  </main>
);

// The link is /track/<token>: the token is the last part of the path.
export function App() {
  const token = location.pathname.split("/").filter(Boolean).pop() ?? "";
  const phone = usePhone();
  const t = pageTexts();
  const { track, route, way, problem } = useTrack(token);
  const trip = track?.kind === "TRIP" ? track.tripStatus : undefined;
  // The customer never sees the vehicle outside their trip, whatever the server says (FTW-341).
  const live = !trip || trip === "ACTIVE" ? track?.live : undefined;
  const place = useVehiclePlace(token, live !== undefined);
  const details = track?.details;
  const now = track && tripOf(track);
  const ends = useTripEnds(token, now);
  // After each start, the next trip is another one.
  const next = useTripEnds(token, details?.hasNextTrip ? `after ${now}` : undefined, true);

  if (!token) return <Notice text={t.noToken} />;
  if (problem === "ended") return <Notice text={t.ended} />;
  if (problem === "unknown") return <Notice text={t.unknown} />;
  if (!track) {
    return problem ? (
      <Notice text={t.notOpened} />
    ) : (
      <main className="track-notice">
        <Loader label={t.opening} />
      </main>
    );
  }

  const at: [number, number] | undefined = live && [live.lat, live.lon];
  const [lat, lon] = route.at(-1) ?? [];
  const near = at && lat !== undefined && lon !== undefined && distanceMeters(at, { lat, lon }) < NEAR_METERS;
  const onWay = trip === "ACTIVE" || details?.tripStartedAt;
  const step = onWay ? (near ? 2 : 1) : !trip ? undefined : trip === "ARRIVED" ? 3 : 0;
  const map = (at || route.length > 0) && <TrackMap track={track} at={at} route={route} way={way} step={step} />;
  const data = { track, live, place, ends, problem };
  const card = details ? <PrivateCard {...data} details={details} next={next} /> : <TrackCard {...data} step={step} />;
  const band = <SosBand details={details} place={place} />;

  if (phone) {
    return (
      <main className="fp-under-sheet">
        <MapSheet label={t.tracking} view={String(step)} map={map}>
          {card}
        </MapSheet>
        {band}
      </main>
    );
  }
  return (
    <main>
      {map}
      <section className="track-card" aria-label={t.tracking}>
        {card}
      </section>
      {band}
    </main>
  );
}
