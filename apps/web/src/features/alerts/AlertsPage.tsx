import { useState } from "react";
import { Button } from "@fleetpulse/ui";
import type { Alert } from "../../model/alert";
import { TopBar } from "../../shell/AppShell";
import { useAlerts, type AlertFilter } from "./useAlerts";

const TYPES: Record<Alert["type"], string> = {
  SOS: "Emergency SOS",
  OFF_ROUTE: "Off route",
  OVER_SPEED: "Speed limit exceeded",
  LOW_BATTERY: "Low battery",
  NO_SIGNAL: "No signal",
  ENGINE_ON: "Engine turned on",
};

const dates = new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: "short" });
const time = (value: string) => dates.format(new Date(value));

/** The position can be older than the SOS, so its time is always shown with it. */
function location({ lat, lon, positionAt }: Alert) {
  if (lat == null || lon == null) return "Unknown";
  return `${lat.toFixed(5)}, ${lon.toFixed(5)}${positionAt ? ` (${time(positionAt)})` : ""}`;
}

export interface AlertsPageProps {
  accessToken: string;
  /** The driver app has its own title: the phone shell already has the heading of the page. */
  phone: boolean;
  onSignIn: () => void;
}

export function AlertsPage({ accessToken, phone, onSignIn }: AlertsPageProps) {
  const [filter, setFilter] = useState<AlertFilter>("open");
  const alerts = useAlerts(accessToken, filter);
  return (
    <>
      {!phone && <TopBar title="Alerts" />}
      <div className="fp-content fp-alerts">
        {phone && (
          <p className="fp-phone-title" aria-hidden="true">
            Alerts
          </p>
        )}
        <div className="fp-segmented fp-alerts__filters" role="group" aria-label="Alert filter">
          {(["open", "all"] as const).map((value) => (
            <button
              key={value}
              type="button"
              className="fp-segmented__item"
              aria-pressed={filter === value}
              onClick={() => setFilter(value)}
            >
              {value === "open" ? "Open" : "All"}
            </button>
          ))}
        </div>
        {alerts.state === "loading" && <p role="status">Loading alerts…</p>}
        {alerts.state === "unauthorized" && (
          <div className="fp-alerts__message">
            <p role="alert">Your session has expired.</p>
            <Button type="button" onClick={onSignIn}>Sign in</Button>
          </div>
        )}
        {alerts.state === "error" && (
          <div className="fp-alerts__message">
            <p role="alert">Could not load alerts.</p>
            <Button type="button" onClick={alerts.retry}>Try again</Button>
          </div>
        )}
        {alerts.state === "empty" && <p className="fp-alerts__empty">No alerts found.</p>}
        {alerts.state === "ready" && (
          <ul className="fp-alerts__list">
            {alerts.rows.map((alert) => (
              <li className="fp-alerts__item" key={alert.id}>
                <div className="fp-alerts__heading">
                  <strong>{alerts.plateFor(alert)}</strong>
                  <span>{TYPES[alert.type]}</span>
                  <span className={alert.closedAt ? "fp-alerts__closed" : "fp-alerts__open"}>
                    {alert.closedAt ? "Closed" : "Open"}
                  </span>
                </div>
                {alert.value != null && <p className="fp-alerts__value">{alert.value}</p>}
                <dl>
                  <div><dt>Started</dt><dd>{time(alert.startedAt)}</dd></div>
                  {alert.type === "SOS" && <div><dt>Location</dt><dd>{location(alert)}</dd></div>}
                  {alert.closedAt && <div><dt>Ended</dt><dd>{time(alert.closedAt)}</dd></div>}
                </dl>
              </li>
            ))}
          </ul>
        )}
      </div>
    </>
  );
}
