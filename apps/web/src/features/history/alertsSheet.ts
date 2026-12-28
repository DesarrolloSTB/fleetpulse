import type { TripRoute } from "../../model/trips";
import { alertValue } from "../alerts/alertValue";
import { ALERT_TEXTS } from "../alerts/texts";
import { FILE_TEXTS } from "./dialogTexts";
import { duration, minutesBetween, positionKey, sheet, text, time, type History } from "./sheet";

/** Who drove at that moment. Outside a trip nobody knows it: the driver of today can be another person. */
const driverAt = (trips: TripRoute[], moment: string) =>
  trips.find(({ startedAt, arrivedAt }) =>
    Date.parse(startedAt!) <= Date.parse(moment) && (!arrivedAt || Date.parse(moment) <= Date.parse(arrivedAt)))?.driverName;

/** One row per alert, the newest first. */
export function alertsSheet(history: History) {
  const t = FILE_TEXTS[history.language];
  const alerts = history.vehicles
    .flatMap(({ plate, trips, alerts }) => alerts.map((alert) => ({ plate, trips, alert })))
    .sort((a, b) => Date.parse(b.alert.startedAt) - Date.parse(a.alert.startedAt));

  return sheet(t.alerts, history, {
    about: "",
    titles: [t.vehicle, t.driver, t.alert, t.detail, t.street, t.start, t.end, t.lasted],
    rows: alerts.map(({ plate, trips, alert: { type, value, lat, lon, startedAt, closedAt } }) => [
      text(plate),
      text(driverAt(trips, startedAt)),
      text(ALERT_TEXTS[history.language].types[type]),
      text(alertValue(value, history.language)),
      text(lat != null && lon != null ? history.streets.get(positionKey({ lat, lon })) : null),
      time(startedAt, t.whenFormat),
      time(closedAt, t.whenFormat),
      duration(minutesBetween(startedAt, closedAt)),
    ]),
  });
}
