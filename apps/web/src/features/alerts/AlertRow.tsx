import type { Alert } from "../../model/alert";
import { timeAgo } from "../shared/format";
import { ALERT_TYPES } from "./alertTypes";

export function AlertIcon({ type }: { type: Alert["type"] }) {
  const { level, icon } = ALERT_TYPES[type];
  return (
    <span className={`fp-alert-icon fp-alert-icon--${level}`} aria-hidden="true">
      <span className="fp-icon" style={{ maskImage: `url("${icon}")` }} />
    </span>
  );
}

export const AlertState = ({ alert }: { alert: Alert }) => (
  <span className={alert.closedAt ? "fp-alert-state" : "fp-alert-state fp-alert-state--open"}>{alert.closedAt ? "Closed" : "Open"}</span>
);

export interface AlertRowProps {
  alert: Alert;
  plate?: string;
  selected?: boolean;
  onSelect: (alert: Alert) => void;
}

/** One alert of the list: what, which vehicle and when. */
export function AlertRow({ alert, plate = "—", selected, onSelect }: AlertRowProps) {
  return (
    <li>
      <button type="button" className="fp-alert" aria-pressed={selected} onClick={() => onSelect(alert)}>
        <AlertIcon type={alert.type} />
        <span className="fp-alert__text">
          <strong>{ALERT_TYPES[alert.type].label}</strong>
          {alert.value && <span>{alert.value}</span>}
        </span>
        <span className="fp-alert__side">
          <b>{plate}</b>
          <span>{timeAgo(alert.startedAt)}</span>
          <AlertState alert={alert} />
        </span>
      </button>
    </li>
  );
}
