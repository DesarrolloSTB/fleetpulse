import { Button } from "@fleetpulse/ui";
import alertIcon from "../../assets/alert.svg";
import type { Alert } from "../../model/alert";
import type { Vehicle } from "../../model/vehicle";
import { alertValue } from "../alerts/alertValue";
import { timeAgo } from "../shared/format";
import { useLanguage } from "../shared/language";
import { CallLink, EMERGENCY_PHONE } from "./CallLink";
import { SOS_TEXTS } from "./texts";

export interface SosRowProps {
  alert: Alert;
  vehicle?: Vehicle;
  /** Only while it sounds. */
  onMute?: () => void;
  /** Only for an admin. */
  onAttend?: () => void;
}

/** One SOS of the red band: which vehicle, who drives it, and what to do. */
export function SosRow({ alert, vehicle, onMute, onAttend }: SosRowProps) {
  const [language] = useLanguage();
  const t = SOS_TEXTS[language];
  return (
    <div className="fp-sosband__row">
      <span className="fp-icon" style={{ maskImage: `url("${alertIcon}")` }} aria-hidden="true" />
      <p>
        <span role="alert">
          <strong>{t.title}</strong> {[vehicle?.plate, vehicle?.driverName, alertValue(alert.value, language)].filter(Boolean).join(" · ")}
        </span>{" "}
        <span>· {timeAgo(alert.startedAt, language)}</span>
      </p>
      {onMute && (
        <button type="button" className="fp-sosband__mute" onClick={onMute}>
          {t.mute}
        </button>
      )}
      <div className="fp-sosband__actions">
        {vehicle?.driverPhone ? (
          <CallLink phone={vehicle.driverPhone}>
            {t.callDriver} <span className="fp-sosband__phone">{vehicle.driverPhone}</span>
          </CallLink>
        ) : (
          <span>{t.noPhone}</span>
        )}
        <CallLink phone={EMERGENCY_PHONE}>{t.call(EMERGENCY_PHONE)}</CallLink>
        {onAttend && (
          <Button type="button" variant="secondary" onClick={onAttend}>
            {t.attend}
          </Button>
        )}
      </div>
    </div>
  );
}
