/** Every date of the apps is in English and in the time of Ecuador, whatever the language of the browser (FTW-286). */
const timeZone = "America/Guayaquil";
const dateTime = new Intl.DateTimeFormat("en-US", { timeZone, dateStyle: "medium", timeStyle: "short" });
const clock = new Intl.DateTimeFormat("en-US", { timeZone, timeStyle: "medium" });
const hour = new Intl.DateTimeFormat("en-US", { timeZone, timeStyle: "short" });
const relative = new Intl.RelativeTimeFormat("en", { numeric: "auto", style: "short" });

/** "Dec 25, 2026, 12:37 PM". */
export function timeLabel(iso: string): string {
  const date = new Date(iso);
  return Number.isNaN(date.getTime()) ? "—" : dateTime.format(date);
}

/** "2:57:41 AM", only for the player of Route history. */
export const clockLabel = (iso: string) => clock.format(new Date(iso));

/** "2:57 AM", for the events of one day. */
export const hourLabel = (iso: string) => hour.format(new Date(iso));

/** "now", "5 min ago", "3 hr ago", "yesterday". */
export function timeAgo(iso: string, now = Date.now()): string {
  const minutes = Math.round((Date.parse(iso) - now) / 60_000);
  if (Number.isNaN(minutes)) return "—";
  if (minutes > -1) return "now";
  const format = (value: number, unit: "minute" | "hour" | "day") => relative.format(Math.round(value), unit).replace(".", "");
  if (minutes > -60) return format(minutes, "minute");
  if (minutes > -24 * 60) return format(minutes / 60, "hour");
  return format(minutes / 60 / 24, "day");
}
