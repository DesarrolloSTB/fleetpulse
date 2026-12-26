import { Button } from "@fleetpulse/ui";
import alertIcon from "../../assets/alert.svg";
import type { Alert } from "../../model/alert";
import type { Vehicle } from "../../model/vehicle";
import { timeAgo } from "../shared/format";
import { CallLink, EMERGENCY_PHONE } from "./CallLink";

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
  return (
    <div className="fp-sosband__row">
      <span className="fp-icon" style={{ maskImage: `url("${alertIcon}")` }} aria-hidden="true" />
      <p>
        <span role="alert">
          <strong>Emergency SOS</strong> {[vehicle?.plate, vehicle?.driverName].filter(Boolean).join(" · ")}
        </span>{" "}
        <span>· {timeAgo(alert.startedAt)}</span>
      </p>
      {onMute && (
        <button type="button" className="fp-sosband__mute" onClick={onMute}>
          Mute
        </button>
      )}
      <div className="fp-sosband__actions">
        {vehicle?.driverPhone ? (
          <CallLink phone={vehicle.driverPhone}>
            Call driver <span className="fp-sosband__phone">{vehicle.driverPhone}</span>
          </CallLink>
        ) : (
          <span>No phone saved</span>
        )}
        <CallLink phone={EMERGENCY_PHONE}>Call 911</CallLink>
        {onAttend && (
          <Button type="button" variant="secondary" onClick={onAttend}>
            Mark as attended
          </Button>
        )}
      </div>
    </div>
  );
}
