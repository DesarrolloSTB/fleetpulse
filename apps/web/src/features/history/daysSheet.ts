import { FILE_TEXTS } from "./dialogTexts";
import { bold, count, day, dayOf, daysBetween, duration, km, minutesBetween, sheet, speed, text, time, type History } from "./sheet";

/** One row per vehicle and day, also for the days without data. */
export function daysSheet(history: History) {
  const { from, to, hasTrips, vehicles, language } = history;
  const t = FILE_TEXTS[language];
  return sheet(t.days, history, {
    about: "",
    titles: [t.vehicle, t.day, ...(hasTrips ? [t.trips] : []), "km", t.timeMoving, t.timeStopped, t.firstStart, t.lastStop, t.topSpeed, t.alerts],
    rows: vehicles.flatMap(({ plate, stats, trips, alerts }) =>
      daysBetween(from, to).map((date) => {
        const stat = stats.find((stat) => stat.date === date);
        const onTheRoad = minutesBetween(stat?.firstStartAt, stat?.lastStopAt);
        return [
          bold(text(plate)),
          day(date, t.dayFormat),
          ...(hasTrips ? [count(trips.filter(({ startedAt }) => dayOf(startedAt) === date).length)] : []),
          km(stat?.distanceKm),
          duration(stat?.movingMinutes),
          duration(onTheRoad === undefined ? undefined : onTheRoad - stat!.movingMinutes),
          time(stat?.firstStartAt),
          time(stat?.lastStopAt),
          speed(stat?.maxSpeedKmh),
          count(alerts.filter(({ startedAt }) => dayOf(startedAt) === date).length),
        ];
      })),
  });
}
