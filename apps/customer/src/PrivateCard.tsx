import type { ReactNode } from "react";
import { duration, initials, StatusBadge, timeAgo, timeLabel, WayMark, Wordmark } from "@fleetpulse/ui";
import { arrivalText, type TripEnds } from "./places";
import { signalOf } from "./signal";
import { pageLanguage, pageTexts } from "./texts";
import type { TrackCardProps } from "./TrackCard";
import type { Track } from "./useTrack";
import { Way } from "./Way";
import { Where } from "./Where";

/** The call button. The phone opens the dialer with the number, and the person confirms the call. */
export const Call = ({ phone }: { phone: string }) => (
  <a className="track-call" href={`tel:${phone.replace(/[^\d+]/g, "")}`}>
    {pageTexts().call}
  </a>
);

interface RowProps {
  mark: ReactNode;
  title: ReactNode;
  detail?: ReactNode;
  children?: ReactNode;
}

const Row = ({ mark, title, detail, children }: RowProps) => (
  <li>
    <span className="track-mark" aria-hidden="true">
      {mark}
    </span>
    <span>
      <strong>{title}</strong>
      {detail && <small>{detail}</small>}
    </span>
    {children}
  </li>
);

/** "moving for 1 h 20 min". Nothing in the first minute. */
function movedFor({ moving, since }: { moving?: boolean; since?: string } = {}): string | undefined {
  if (!since) return undefined;
  const minutes = (Date.now() - Date.parse(since)) / 60_000;
  if (minutes < 1) return undefined;
  const t = pageTexts();
  return (moving ? t.movingFor : t.stoppedFor)(duration(minutes));
}

export interface PrivateCardProps extends Omit<TrackCardProps, "step"> {
  details: NonNullable<Track["details"]>;
  next: TripEnds;
}

/** The vehicle, its driver and its trips, for a person that somebody of the account chose (FTW-346). */
export function PrivateCard({ track, details, live, place, ends, next, problem }: PrivateCardProps) {
  const language = pageLanguage();
  const t = pageTexts();
  const { badge, reports } = signalOf(live);
  const movement = reports ? live?.movement : undefined;
  const now = details.tripStartedAt && <Way ends={ends} other={t.trip} />;
  const later = details.hasNextTrip && <Way ends={next} other={t.nextTrip} />;
  const arrival = arrivalText(details.tripStartedAt ? ends : next);
  return (
    <div className="track-data">
      <header>
        <Wordmark />
        {live && <StatusBadge status={badge} label={movement && (movement.moving ? t.moving : t.stopped)} language={language} />}
      </header>
      <h1>
        <span role="status">{now && arrival ? (details.sosAt ? t.wentTo : t.goesTo)(track.plate ?? "", arrival) : track.plate}</span>
      </h1>
      {problem && <p role="alert">{problem === "offline" ? t.offline : t.server}</p>}
      {live ? (
        <Where place={place} speed={reports ? (live.speed ?? 0) : undefined} detail={movedFor(movement)} />
      ) : (
        <p>{t.waiting}</p>
      )}
      <ul className="track-rows">
        {details.driverName && (
          <Row mark={initials(details.driverName)} title={details.driverName} detail={t.driver}>
            {/* With an open SOS, the band has the button. */}
            {details.driverPhone && !details.sosAt && <Call phone={details.driverPhone} />}
          </Row>
        )}
        {(now || later) && <Row mark={<WayMark />} title={now || later} detail={now ? later && <>{t.later} {later}</> : t.nextTrip} />}
        {live?.recordedAt && (
          <Row
            mark={<i className="track-signal" data-signal={live.gpsSignal} />}
            title={live.gpsSignal ? t.signals[live.gpsSignal] : t.position}
            detail={t.lastPosition(timeAgo(live.recordedAt, language))}
          />
        )}
      </ul>
      <p className="track-end">{details.untilArrival ? t.endsOnArrival(arrival) : track.expiresAt && t.endsAt(timeLabel(track.expiresAt, language))}</p>
    </div>
  );
}
