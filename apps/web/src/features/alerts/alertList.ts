import type { Alert } from "../../model/alert";
import { dayName, localDay } from "../map/lastWeek";
import type { Language } from "../shared/language";
import { ALERT_TEXTS } from "./texts";

/** Empty text means "all". */
export interface AlertFilters {
  open: boolean;
  vehicleId: string;
  type: Alert["type"] | "";
  /** Year-month-day in Ecuador. */
  day: string;
}

export const NO_FILTERS: AlertFilters = { open: true, vehicleId: "", type: "", day: "" };

export interface AlertGroup {
  title: string;
  alerts: Alert[];
}

const DAY_MS = 86_400_000;
const dayOf = ({ startedAt }: Alert) => localDay.format(Date.parse(startedAt));
/** To enter or leave a place is one moment: it has no end, and nothing stays open. */
export const isMoment = ({ type }: Alert) => type === "ZONE_ENTERED" || type === "ZONE_LEFT";
export const isOpenSos = ({ type, closedAt }: Alert) => type === "SOS" && !closedAt;

export function matchesFilters(alert: Alert, { vehicleId, type, day }: AlertFilters): boolean {
  return (!vehicleId || alert.vehicleId === vehicleId) && (!type || alert.type === type) && (!day || dayOf(alert) === day);
}

function dayTitle(day: string, language: Language, now: number): string {
  if (day === localDay.format(now)) return ALERT_TEXTS[language].dayToday;
  if (day === localDay.format(now - DAY_MS)) return ALERT_TEXTS[language].yesterday;
  return dayName(day, { weekday: "long", month: "long", day: "numeric" }, language);
}

/** The open SOS first, and then the days, from new to old. */
export function groupAlerts(alerts: Alert[], language: Language = "en", now = Date.now()): AlertGroup[] {
  const groups = new Map<string, Alert[]>();
  const newest = [...alerts].sort((a, b) => Date.parse(b.startedAt) - Date.parse(a.startedAt));
  for (const alert of [...newest.filter(isOpenSos), ...newest.filter((alert) => !isOpenSos(alert))]) {
    const title = isOpenSos(alert) ? ALERT_TEXTS[language].emergency : dayTitle(dayOf(alert), language, now);
    groups.set(title, [...(groups.get(title) ?? []), alert]);
  }
  return [...groups].map(([title, alerts]) => ({ title, alerts }));
}
