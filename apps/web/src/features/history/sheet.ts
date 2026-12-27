import { LOCALES, type Language } from "@fleetpulse/ui";
import type { CellObject, Row } from "write-excel-file/universal-single-thread";
import type { Alert } from "../../model/alert";
import type { TripRoute } from "../../model/trips";
import type { DailyStats } from "../../services/statsService";
import { DAY_MS, localDay } from "../map/lastWeek";
import { FILE_TEXTS } from "./dialogTexts";

export interface VehicleHistory {
  plate: string;
  driver?: string | null;
  /** Only the days with positions. */
  stats: DailyStats[];
  /** Each trip from A to B that started. */
  trips: TripRoute[];
  alerts: Alert[];
}

export interface History {
  company?: string;
  /** Who downloads the file. */
  user: string;
  from: string;
  to: string;
  /** False in the Personal plan. */
  hasTrips: boolean;
  vehicles: VehicleHistory[];
  /** By `positionKey`. */
  streets: Map<string, string>;
  language: Language;
}

type Maybe<T> = T | null | undefined;

const ECUADOR = -5 * 3_600_000;
const BLUE = "#3b62ad";
const GREY = "#5b6470";
const LINE = { borderColor: "#d9dee5", borderStyle: "thin" as const };

/** About 11 meters, as the saved addresses of the server. */
export const positionKey = ({ lat, lon }: { lat: number; lon: number }) => `${lat.toFixed(4)},${lon.toFixed(4)}`;
export const dayOf = (time: Maybe<string>) => localDay.format(Date.parse(time!));
export const minutesBetween = (start: Maybe<string>, end: Maybe<string>) =>
  start && end ? (Date.parse(end) - Date.parse(start)) / 60_000 : undefined;
/** Undefined without values: zero would say that the vehicle did not move. */
export const sum = (values: Maybe<number>[]) => {
  const known = values.filter((value) => value != null);
  return known.length ? known.reduce((total, value) => total + value, 0) : undefined;
};

export function daysBetween(from: string, to: string): string[] {
  const days = (Date.parse(to) - Date.parse(from)) / DAY_MS + 1;
  return Array.from({ length: days }, (_, index) => new Date(Date.parse(from) + index * DAY_MS).toISOString().slice(0, 10));
}

export function dates(from: string, to: string, language: Language, options: Intl.DateTimeFormatOptions = {}): string {
  const format = new Intl.DateTimeFormat(LOCALES[language], { month: "short", day: "numeric", timeZone: "UTC", ...options });
  return format.formatRange(Date.parse(from), Date.parse(to));
}

// The type makes it a text, never a formula: names come from the user. `sheet` writes "Not available" in an empty one.
export const text = (value: Maybe<string>): CellObject =>
  value ? { value, type: String } : { value: "", type: String, textColor: GREY };
export const bold = (cell: CellObject): CellObject => ({ ...cell, fontWeight: "bold" });
const number = (value: Maybe<number>, format: string): CellObject =>
  value == null ? { ...text(null), align: "right" } : { value, type: Number, format, align: "right" };
/** A zero is a real zero, and it looks like a dash. */
export const count = (value: number) => number(value, '0;-0;"–"');
export const speed = (value: Maybe<number>) => number(value, "0");
export const km = (value: Maybe<number>) => number(value, "0.0");
export const duration = (minutes: Maybe<number>) => number(minutes == null ? null : minutes / 1440, "[h]:mm");
export const day = (value: string, format: string): CellObject => ({ value: new Date(value), type: Date, format, align: "left" });
// Excel has no time zones: the cell keeps the clock of Ecuador.
export const time = (value: Maybe<string>, format = "hh:mm"): CellObject =>
  value ? { value: new Date(Date.parse(value) + ECUADOR), type: Date, format, align: "right" } : { ...text(null), align: "right" };

interface Table {
  about: string;
  /** Rows between the title and the table. */
  top?: Row[];
  titles: string[];
  rows: CellObject[][];
  total?: (CellObject | null)[];
}

/** How wide a cell is. A date is as wide as its format. */
const letters = (cell: Maybe<CellObject>) => (typeof cell?.value === "string" ? cell.value : (cell?.format ?? "")).length;

/** One sheet with the look of FleetPulse. */
export function sheet(name: string, { company, from, to, language }: History, { about, top = [], titles, ...table }: Table) {
  const written = <T extends Row[number]>(cell: T): T =>
    cell && typeof cell === "object" && "value" in cell && cell.value === "" ? { ...cell, value: FILE_TEXTS[language].notAvailable } : cell;
  const rows = table.rows.map((row) => row.map(written));
  const total = table.total?.map(written);
  const data: Row[] = [
    [{ value: ["FleetPulse", company].filter(Boolean).join(" · "), type: String, fontWeight: "bold", fontSize: 14, textColor: BLUE }],
    [{ value: `${name} · ${dates(from, to, language, { year: "numeric" })}${about}`, type: String, textColor: GREY }],
    [],
    ...top.map((row) => row.map(written)),
    titles.map((value, index) => ({ value, type: String, align: rows[0]?.[index]?.align, fontWeight: "bold", textColor: "#ffffff", backgroundColor: BLUE, ...LINE })),
  ];
  return {
    sheet: name,
    orientation: "landscape" as const,
    stickyRowsCount: data.length,
    columns: titles.map((title, index) => ({
      width: Math.min(45, Math.max(8, title.length, ...[...rows, total ?? []].map((row) => letters(row[index]))) + 3),
    })),
    data: [
      ...data,
      ...rows.map((row) => row.map((cell) => ({ ...cell, ...LINE }))),
      ...(total ? [titles.map((_, index) => ({ ...total[index], fontWeight: "bold" as const, backgroundColor: "#ecf1f9", ...LINE, topBorderColor: BLUE, topBorderStyle: "medium" as const }))] : []),
    ] as Row[],
  };
}
