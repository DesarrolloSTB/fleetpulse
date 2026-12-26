/** Every date of the apps is in English and in the time of Ecuador, whatever the language of the browser (FTW-286). */
const timeZone = "America/Guayaquil";
const dateTime = new Intl.DateTimeFormat("en-US", { timeZone, dateStyle: "medium", timeStyle: "short" });

/** "Dec 25, 2026, 12:37 PM". */
export function timeLabel(iso: string): string {
  const date = new Date(iso);
  return Number.isNaN(date.getTime()) ? "—" : dateTime.format(date);
}
