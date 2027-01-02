import type { Alert } from "../../model/alert";
import { timeAgo } from "../shared/format";
import { useLanguage, useTexts } from "../shared/language";
import { isMoment } from "./alertList";
import { ALERT_TYPES } from "./alertTypes";
import { alertValue } from "./alertValue";
import { ALERT_TEXTS } from "./texts";

export function AlertIcon({ type }: { type: Alert["type"] }) {
  const { level, icon } = ALERT_TYPES[type];
  return (
    <span className={`fp-alert-icon fp-alert-icon--${level}`} aria-hidden="true">
      <span className="fp-icon" style={{ maskImage: `url("${icon}")` }} />
    </span>
  );
}

export function AlertState({ alert }: { alert: Alert }) {
  const t = useTexts(ALERT_TEXTS);
  if (isMoment(alert)) return null;
  return <span className={alert.closedAt ? "fp-alert-state" : "fp-alert-state fp-alert-state--open"}>{alert.closedAt ? t.closed : t.open}</span>;
}

export interface AlertRowProps {
  alert: Alert;
  plate?: string;
  selected?: boolean;
  onSelect: (alert: Alert) => void;
}

/** One alert of the list: what, which vehicle and when. */
export function AlertRow({ alert, plate = "—", selected, onSelect }: AlertRowProps) {
  const [language] = useLanguage();
  return (
    <li>
      <button type="button" className="fp-alert" aria-pressed={selected} onClick={() => onSelect(alert)}>
        <AlertIcon type={alert.type} />
        <span className="fp-alert__text">
          <strong>{ALERT_TEXTS[language].types[alert.type]}</strong>
          {alert.value && <span>{alertValue(alert.value, language)}</span>}
        </span>
        <span className="fp-alert__side">
          <b>{plate}</b>
          <span>{timeAgo(alert.startedAt, language)}</span>
          <AlertState alert={alert} />
        </span>
      </button>
    </li>
  );
}
