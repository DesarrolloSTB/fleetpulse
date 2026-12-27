import type { CellObject, Row } from "write-excel-file/universal-single-thread";
import { dayName } from "../map/lastWeek";
import { timeLabel } from "../shared/format";
import type { Language } from "../shared/language";
import { TRIP_TEXTS } from "../trips/texts";
import { FILE_TEXTS } from "./dialogTexts";
import { bold, count, dates, dayOf, daysBetween, duration, km, sheet, sum, text, type History, type VehicleHistory } from "./sheet";

/** One column per day, or per week (from Monday) with more than seven days. */
function periods(days: string[], language: Language) {
  if (days.length <= 7) return days.map((day) => ({ title: `${dayName(day, { weekday: "short" }, language)} ${Number(day.slice(8))}`, days: [day] }));
  const weeks: string[][] = [];
  for (const day of days) {
    if (!weeks.length || new Date(day).getUTCDay() === 1) weeks.push([]);
    weeks.at(-1)!.push(day);
  }
  return weeks.map((week) => ({ title: dates(week[0]!, week.at(-1)!, language), days: week }));
}

/** The numbers in big letters over the table, each one on its part of the columns. */
function cards(numbers: [CellObject, string][], columns: number): Row[] {
  const span = Math.floor(columns / numbers.length);
  const row = (cell: (index: number) => CellObject): Row =>
    numbers.flatMap((_, index) => {
      const columnSpan = index === numbers.length - 1 ? columns - span * index : span;
      return [{ ...cell(index), align: "center" as const, backgroundColor: "#f7f9fc", columnSpan }, ...Array<null>(columnSpan - 1).fill(null)];
    });
  return [row((index) => ({ ...bold(numbers[index]![0]), fontSize: 16 })), row((index) => text(numbers[index]![1]))];
}

/** What each vehicle did: which one worked more, and which one did not move. */
export function summarySheet(history: History) {
  const { from, to, hasTrips, vehicles, user, language } = history;
  const t = FILE_TEXTS[language];
  const days = daysBetween(from, to);
  const columns = periods(days, language);

  // The same numbers for one vehicle and for the total, so they always agree.
  const numbers = (list: VehicleHistory[]) => {
    const trips = list.flatMap((vehicle) => vehicle.trips);
    const stats = list.flatMap((vehicle) => vehicle.stats);
    const used = ({ stats, trips }: VehicleHistory, day: string) =>
      // Less than 0.05 km is shown as 0.0.
      stats.some(({ date, distanceKm }) => date === day && distanceKm >= 0.05) || trips.some(({ startedAt }) => dayOf(startedAt) === day);
    return {
      periods: columns.map((period) =>
        hasTrips
          ? count(trips.filter(({ startedAt }) => period.days.includes(dayOf(startedAt))).length)
          : km(sum(stats.filter(({ date }) => period.days.includes(date)).map(({ distanceKm }) => distanceKm)))),
      trips: count(trips.length),
      withoutCustomer: count(trips.filter(({ customerName }) => !customerName).length),
      km: km(sum(stats.map(({ distanceKm }) => distanceKm))),
      hours: duration(sum(stats.map(({ movingMinutes }) => movingMinutes))),
      idle: count(list.reduce((total, vehicle) => total + days.filter((day) => !used(vehicle, day)).length, 0)),
      alerts: count(list.flatMap(({ alerts }) => alerts).length),
    };
  };
  const cells = (row: ReturnType<typeof numbers>) => [
    ...row.periods,
    ...(hasTrips ? [bold(row.trips), row.withoutCustomer] : []),
    row.km, row.hours, row.idle, row.alerts,
  ];
  const all = numbers(vehicles);
  const titles = [
    t.vehicle, t.driver, ...columns.map(({ title }) => title),
    ...(hasTrips ? [t.trips, TRIP_TEXTS[language].withoutCustomer] : []),
    "km", t.hoursMoving, t.daysWithoutUse, t.alerts,
  ];

  return sheet(t.summary, history, {
    about: t.downloaded(timeLabel(new Date().toISOString(), language), user),
    top: [
      ...cards([...(hasTrips ? [[all.trips, t.cards.trips] as [CellObject, string]] : []), [all.km, "km"], [all.hours, t.cards.hours], [all.alerts, t.cards.alerts]], titles.length),
      [text((hasTrips ? t.tripsBy : t.kilometersBy)[days.length > 7 ? "week" : "day"])],
    ],
    titles,
    rows: vehicles.map((vehicle) => [
      bold(text(vehicle.plate)),
      // The drivers of its trips. Without trips, the driver of today.
      text([...new Set(vehicle.trips.map(({ driverName }) => driverName).filter(Boolean))].join(", ") || vehicle.driver),
      ...cells(numbers([vehicle])),
    ]),
    total: [text(t.total), null, ...cells(all)],
  });
}
