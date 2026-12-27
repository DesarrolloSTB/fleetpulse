import { StatusBadge, VehicleIcon, Wordmark } from "@fleetpulse/ui";
import { Progress } from "./Progress";
import type { Place } from "./places";
import { signalOf } from "./signal";
import { pageLanguage, pageTexts } from "./texts";
import type { Problem, Track } from "./useTrack";

export interface TrackCardProps {
  track: Track;
  /** The number of the step of a trip; undefined in the link of a vehicle. */
  step?: number;
  /** Only while the link can show the vehicle. */
  live: Track["live"];
  place: Place;
  ends: { origin: Place; destination: Place };
  problem?: Problem;
}

/** "Tulcán → Quito", or the two streets when the city is the same. */
function way({ origin, destination }: TrackCardProps["ends"]) {
  const part = origin.city === destination.city ? "street" : "city";
  return origin[part] && destination[part] ? `${origin[part]} → ${destination[part]}` : "";
}

function Badge({ step, live }: Pick<TrackCardProps, "step" | "live">) {
  const t = pageTexts();
  if (step === 0) return <StatusBadge status="no-data" label={t.notStarted} />;
  if (step === 3) {
    return (
      <span className="fp-badge track-badge--done">
        <span aria-hidden="true">✓</span>
        {t.steps[3]}
      </span>
    );
  }
  const { badge } = signalOf(live);
  return live && <StatusBadge status={badge} label={badge === "online" ? t.live : undefined} language={pageLanguage()} />;
}

function Where({ place, speed }: { place: Place; speed?: number }) {
  return (
    <div className="track-place">
      <p>
        <strong>{place.street || place.city || pageTexts().onMap}</strong>
        {place.street && place.city && <small>{place.city}</small>}
      </p>
      {speed !== undefined && (
        <p className="track-speed">
          {Math.round(speed)} <small>km/h</small>
        </p>
      )}
    </div>
  );
}

/** What happens now with the trip or with the vehicle of the link. It never shows an hour. */
export function TrackCard({ track, step, live, place, ends, problem }: TrackCardProps) {
  const type = track.vehicleType ?? "CAR";
  const t = pageTexts();
  const name = t.types[type];
  return (
    <div className="track-data">
      <header>
        <Wordmark />
        <Badge step={step} live={live} />
      </header>
      <h1 role="status">{step === undefined ? track.plate : t.titles[step]}</h1>
      {problem && <p role="alert">{problem === "offline" ? t.offline : t.server}</p>}
      {step !== undefined && (
        <>
          <p className="track-way">{way(ends)}</p>
          <Progress now={step} />
        </>
      )}
      {step === 0 ? (
        <p>{t.beforeStart}</p>
      ) : step === 3 ? (
        <Where place={ends.destination} />
      ) : live ? (
        <Where place={place} speed={signalOf(live).reports ? (live.speed ?? 0) : undefined} />
      ) : (
        <p>{t.waiting}</p>
      )}
      <p className="track-plate">
        <VehicleIcon type={type} />
        {step === undefined ? name : `${name} ${track.plate}`}
      </p>
    </div>
  );
}
