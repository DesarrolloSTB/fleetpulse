import { LOCALES, type Language } from "@fleetpulse/ui";
import type { DailyStats } from "../../services/statsService";
import { decimal } from "../shared/format";

export const DAY_MS = 86_400_000;
// The API counts the days in the time of Ecuador. The en-CA format is year-month-day.
export const localDay = new Intl.DateTimeFormat("en-CA", { timeZone: "America/Guayaquil", year: "numeric", month: "2-digit", day: "2-digit" });

/** The last seven days, today included and at the end. */
export function lastWeek(now: number): string[] {
  return [6, 5, 4, 3, 2, 1, 0].map((ago) => localDay.format(now - ago * DAY_MS));
}

/** A day without data is a day with zeros. */
export function fillWeek(days: string[], stats: DailyStats[]): DailyStats[] {
  return days.map((date) =>
    stats.find((day) => day.date === date) ?? { date, distanceKm: 0, movingMinutes: 0, maxSpeedKmh: 0, alertCount: 0 });
}

export function dayName(date: string, options: Intl.DateTimeFormatOptions, language: Language = "en"): string {
  return new Date(`${date}T00:00:00Z`).toLocaleDateString(LOCALES[language], { ...options, timeZone: "UTC" });
}

export function kilometers(km: number, language: Language = "en"): string {
  return `${decimal(km, language)} km`;
}

export function duration(minutes: number): string {
  const total = Math.round(minutes);
  return total < 60 ? `${total} min` : `${Math.floor(total / 60)} h ${total % 60} min`;
}
