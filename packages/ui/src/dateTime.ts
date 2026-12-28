export type Language = "en" | "es";
export const LOCALES: Record<Language, string> = { en: "en-US", es: "es-EC" };

/** Every date of the apps is in the time of Ecuador and in the language of the app, whatever the browser has (FTW-286, FTW-315). */
const timeZone = "America/Guayaquil";
const formatsOf = (locale: string) => ({
  dateTime: new Intl.DateTimeFormat(locale, { timeZone, dateStyle: "medium", timeStyle: "short" }),
  clock: new Intl.DateTimeFormat(locale, { timeZone, timeStyle: "medium" }),
  hour: new Intl.DateTimeFormat(locale, { timeZone, timeStyle: "short" }),
  relative: new Intl.RelativeTimeFormat(locale, { numeric: "auto", style: "short" }),
});
const FORMATS = { en: formatsOf(LOCALES.en), es: formatsOf(LOCALES.es) };

/** "Dec 25, 2026, 12:37 PM". */
export function timeLabel(iso: string, language: Language = "en"): string {
  const date = new Date(iso);
  return Number.isNaN(date.getTime()) ? "—" : FORMATS[language].dateTime.format(date);
}

/** "2:57:41 AM", only for the player of Route history. */
export const clockLabel = (iso: string, language: Language = "en") => FORMATS[language].clock.format(new Date(iso));

/** "2:57 AM", for the events of one day. */
export const hourLabel = (iso: string, language: Language = "en") => FORMATS[language].hour.format(new Date(iso));

/** "now", "5 min ago", "3 hr ago", "yesterday". */
export function timeAgo(iso: string, language: Language = "en", now = Date.now()): string {
  const minutes = Math.round((Date.parse(iso) - now) / 60_000);
  if (Number.isNaN(minutes)) return "—";
  if (minutes > -1) return language === "es" ? "ahora" : "now";
  const format = (value: number, unit: "minute" | "hour" | "day") => FORMATS[language].relative.format(Math.round(value), unit).replace(".", "");
  if (minutes > -60) return format(minutes, "minute");
  if (minutes > -24 * 60) return format(minutes / 60, "hour");
  return format(minutes / 60 / 24, "day");
}

/** "35 min", "1 h 20 min". */
export function duration(minutes: number): string {
  const total = Math.round(minutes);
  return total < 60 ? `${total} min` : `${Math.floor(total / 60)} h ${total % 60} min`;
}
