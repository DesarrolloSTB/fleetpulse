import type { Row } from "write-excel-file/universal-single-thread";
import type { Alert } from "../../model/alert";
import type { Trip } from "../../model/trips";
import type { DailyStats } from "../../services/statsService";
import { ALERT_TYPES } from "../alerts/alertTypes";
import { placeLabel } from "../shared/format";
import { STATES } from "../trips/StopLine";

export interface History {
  /** Undefined in the Personal plan, which has no trips. */
  trips?: Trip[];
  days: { plate: string; stats: DailyStats[] }[];
  alerts: { plate: string; alert: Alert }[];
}

const ECUADOR = -5 * 3_600_000;

const title = (value: string) => ({ value, fontWeight: "bold" as const });
// The type makes it a text, never a formula: names come from the user.
const text = (value: string | null | undefined) => (value ? { value, type: String } : null);
const number = (value: number, format: string) => ({ value, type: Number, format });
const day = (value: string) => ({ value: new Date(value), type: Date, format: "yyyy-mm-dd" });
// Excel has no time zones: the cell keeps the clock of Ecuador.
const time = (value: string | null | undefined) =>
  value ? { value: new Date(Date.parse(value) + ECUADOR), type: Date, format: "yyyy-mm-dd hh:mm" } : null;

const sheet = (name: string, titles: string[], widths: number[], rows: Row[]) => ({
  sheet: name,
  stickyRowsCount: 1,
  columns: widths.map((width) => ({ width })),
  data: [titles.map(title), ...rows],
});

export function historySheets({ trips, days, alerts }: History) {
  return [
    ...(trips
      ? [
          sheet("Trips", ["Vehicle", "Route", "Customer", "State", "Start", "Arrival"], [12, 48, 28, 14, 18, 18],
            trips.flatMap((trip) => trip.routes.map((route) => [
              text(trip.vehiclePlate),
              text(`${placeLabel(route.origin)} → ${placeLabel(route.destination)}`),
              text(route.customerName),
              text(STATES[route.status.toLowerCase() as keyof typeof STATES]),
              time(route.startedAt),
              time(route.arrivedAt),
            ]))),
        ]
      : []),
    sheet("Days", ["Vehicle", "Day", "Distance (km)", "Time moving (min)", "Top speed (km/h)", "Alerts"], [12, 12, 14, 18, 18, 10],
      days.flatMap(({ plate, stats }) => stats.map((stat) => [
        text(plate),
        day(stat.date),
        number(stat.distanceKm, "0.0"),
        number(stat.movingMinutes, "0"),
        number(stat.maxSpeedKmh, "0"),
        number(stat.alertCount, "0"),
      ]))),
    sheet("Alerts", ["Vehicle", "Type", "Value", "Start", "End"], [12, 24, 28, 18, 18],
      alerts.map(({ plate, alert }) => [
        text(plate),
        text(ALERT_TYPES[alert.type].label),
        text(alert.value),
        time(alert.startedAt),
        time(alert.closedAt),
      ])),
  ];
}

export async function historyFile(history: History): Promise<Blob> {
  // The version without workers: the security policy of the server blocks the workers of this library.
  const { default: writeExcelFile } = await import("write-excel-file/universal-single-thread");
  return writeExcelFile(historySheets(history)).toBlob();
}
