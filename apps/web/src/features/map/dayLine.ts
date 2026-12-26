import type { Position } from "../../services/historyService";

const STOP_METERS = 100;
const STOP_MINUTES = 5;
const METERS_PER_DEGREE = 111_195;

export interface Stop extends Position {
  until: string;
  minutes: number;
}

/** Good enough for some hundred meters. */
const meters = (a: Position, b: Position) =>
  Math.hypot(a.lat - b.lat, (a.lon - b.lon) * Math.cos((a.lat * Math.PI) / 180)) * METERS_PER_DEGREE;

/** The places where the vehicle stayed five minutes or more. The speed is not used: some phones do not send it. */
function stopsOf(points: Position[]): Stop[] {
  const stops: Stop[] = [];
  let first = 0;
  points.forEach((point, index) => {
    const start = points[first]!;
    const stays = meters(start, point) < STOP_METERS;
    if (stays && index < points.length - 1) return;
    const until = (stays ? point : points[index - 1]!).recordedAt;
    const minutes = Math.round((Date.parse(until) - Date.parse(start.recordedAt)) / 60_000);
    if (minutes >= STOP_MINUTES) stops.push({ ...start, until, minutes });
    first = index;
  });
  return stops;
}

/** The day of a vehicle (FTW-312): when it left, its stops, and the stop where it still waits. Null when it did not move. */
export function dayLine(points: Position[]) {
  const stops = stopsOf(points);
  const last = points.at(-1)?.recordedAt;
  const night = stops[0]?.recordedAt === points[0]?.recordedAt ? stops.shift() : undefined;
  const start = night?.until ?? points[0]?.recordedAt;
  if (start === undefined || start === last) return null;
  const waiting = stops.at(-1)?.until === last ? stops.pop() : undefined;
  return { start, stops, waiting };
}
