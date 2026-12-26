import type { TripRoute } from "../../model/trips";
import { ALERT_TYPES } from "../alerts/alertTypes";
import { duration, minutesBetween, positionKey, sheet, text, time, type History } from "./sheet";

const WHEN = "mmm d, hh:mm";

/** Who drove at that moment. Outside a trip nobody knows it: the driver of today can be another person. */
const driverAt = (trips: TripRoute[], moment: string) =>
  trips.find(({ startedAt, arrivedAt }) =>
    Date.parse(startedAt!) <= Date.parse(moment) && (!arrivedAt || Date.parse(moment) <= Date.parse(arrivedAt)))?.driverName;

/** One row per alert, the newest first. */
export function alertsSheet(history: History) {
  const alerts = history.vehicles
    .flatMap(({ plate, trips, alerts }) => alerts.map((alert) => ({ plate, trips, alert })))
    .sort((a, b) => Date.parse(b.alert.startedAt) - Date.parse(a.alert.startedAt));

  return sheet("Alerts", history, {
    about: "",
    titles: ["Vehicle", "Driver", "Alert", "Detail", "Street", "Start", "End", "Lasted"],
    rows: alerts.map(({ plate, trips, alert: { type, value, lat, lon, startedAt, closedAt } }) => [
      text(plate),
      text(driverAt(trips, startedAt)),
      text(ALERT_TYPES[type].label),
      text(value),
      text(lat != null && lon != null ? history.streets.get(positionKey({ lat, lon })) : null),
      time(startedAt, WHEN),
      time(closedAt, WHEN),
      duration(minutesBetween(startedAt, closedAt)),
    ]),
  });
}
