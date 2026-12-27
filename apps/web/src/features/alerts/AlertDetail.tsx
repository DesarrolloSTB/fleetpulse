import { useState } from "react";
import { Button, liquidGlass } from "@fleetpulse/ui";
import type { Alert } from "../../model/alert";
import type { Role } from "../../model/user";
import type { Vehicle } from "../../model/vehicle";
import { answerAlert } from "../../services/alertService";
import type { Navigate } from "../../shell/menu";
import { localDay } from "../map/lastWeek";
import { timeLabel } from "../shared/format";
import { useTexts } from "../shared/language";
import { NoteDialog } from "../shared/NoteDialog";
import { PlaceAddress } from "../shared/PlaceAddress";
import { AttendDialog } from "../sos/AttendDialog";
import { CallLink, EMERGENCY_PHONE } from "../sos/CallLink";
import { isOpenSos } from "./alertList";
import { AlertIcon, AlertState } from "./AlertRow";
import { ALERT_TEXTS } from "./texts";

/** The position can be older than the alert, so its time is always shown with it. */
function placeText({ lat, lon, positionAt }: Alert) {
  if (lat == null || lon == null) return "Location not available";
  return `${lat.toFixed(5)}, ${lon.toFixed(5)}${positionAt ? ` (${timeLabel(positionAt)})` : ""}`;
}

export interface AlertDetailProps {
  accessToken: string;
  alert: Alert;
  vehicle?: Vehicle;
  role: Role;
  onNavigate: Navigate;
  onClose: () => void;
}

/** The chosen alert, over the map, with what a person can do about it. */
export function AlertDetail({ accessToken, alert, vehicle, role, onNavigate, onClose }: AlertDetailProps) {
  const [attending, setAttending] = useState(false);
  const [answering, setAnswering] = useState(false);
  const label = useTexts(ALERT_TEXTS).types[alert.type];
  const openSos = isOpenSos(alert);
  const plate = vehicle?.plate ?? "the vehicle";
  const facts = [
    ["Vehicle", vehicle?.plate ?? "—"],
    ["Driver", vehicle?.driverName ?? "—"],
    ["Started", timeLabel(alert.startedAt)],
    ["Ended", alert.closedAt ? timeLabel(alert.closedAt) : "Still open"],
  ];
  return (
    <>
      <aside className="fp-vehicle-panel fp-glass" ref={liquidGlass} aria-label={label}>
        <header className="fp-vehicle-panel__head">
          <AlertIcon type={alert.type} />
          <div>
            <h2 className="fp-vehicle-panel__title">{label}</h2>
            {alert.value && <p>{alert.value}</p>}
            <AlertState alert={alert} />
          </div>
          <button type="button" className="fp-vehicle-panel__close" aria-label="Close" autoFocus onClick={onClose}>
            ×
          </button>
        </header>
        <dl className="fp-vehicle-panel__facts">
          {facts.map(([name, value]) => (
            <div key={name}>
              <dt>{name}</dt>
              <dd>{value}</dd>
            </div>
          ))}
          <div className="fp-alert-place">
            <dt>Place</dt>
            {alert.lat != null && alert.lon != null && (
              <dd>
                <PlaceAddress accessToken={accessToken} lat={alert.lat} lon={alert.lon} />
              </dd>
            )}
            <dd>{placeText(alert)}</dd>
          </div>
          {alert.answer && (
            <div className="fp-alert-place">
              <dt>It was</dt>
              <dd>{`${alert.answeredBy}: ${alert.answer}`}</dd>
            </div>
          )}
        </dl>
        <div className="fp-alert-actions">
          {/* A driver does not call themselves, and has no route history. */}
          {role !== "DRIVER" && vehicle?.driverPhone && <CallLink phone={vehicle.driverPhone}>Call driver</CallLink>}
          {openSos && <CallLink phone={EMERGENCY_PHONE}>Call 911</CallLink>}
          {role !== "DRIVER" && (
            <Button type="button" variant="secondary" onClick={() => onNavigate("history", alert.vehicleId, localDay.format(Date.parse(alert.startedAt)))}>
              See the route
            </Button>
          )}
          {alert.type === "POWER_CUT" && !alert.answer && (
            <Button type="button" onClick={() => setAnswering(true)}>
              It was me
            </Button>
          )}
          {openSos && role === "ACCOUNT_ADMIN" && (
            <Button type="button" variant="danger" onClick={() => setAttending(true)}>
              Mark as attended
            </Button>
          )}
        </div>
      </aside>
      {/* Outside the panel: glass would keep the window inside it. */}
      {attending && <AttendDialog accessToken={accessToken} alert={alert} plate={plate} onClose={() => setAttending(false)} />}
      {answering && (
        <NoteDialog
          title={`The GPS of ${plate} has no power`}
          question="Why did you disconnect it?"
          action="It was me"
          maxLength={200}
          alreadyDone={404}
          save={(reason) => answerAlert(accessToken, alert.id, reason)}
          onClose={() => setAnswering(false)}
        />
      )}
    </>
  );
}
