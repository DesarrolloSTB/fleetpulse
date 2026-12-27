import { timeAgo } from "@fleetpulse/ui";
import type { Place } from "./places";
import { Call } from "./PrivateCard";
import { pageLanguage, pageTexts } from "./texts";
import type { Track } from "./useTrack";

/** Over the map while the driver asks for help. This page has no sound: it is not the alarm of the account (FTW-346). */
export function SosBand({ details, place }: { details: Track["details"]; place: Place }) {
  if (!details?.sosAt) return null;
  const t = pageTexts();
  return (
    <div className="track-sos" role="alert">
      <p>
        <strong>{t.askedForHelp(details.driverName ?? t.driver)}</strong>
        <small>{[timeAgo(details.sosAt, pageLanguage()), place.city].filter(Boolean).join(" · ")}</small>
      </p>
      {details.driverPhone && <Call phone={details.driverPhone} />}
    </div>
  );
}
