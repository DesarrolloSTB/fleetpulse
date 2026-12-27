const EARTH_RADIUS_M = 6_371_000;

/** The points of a line on the map, as [lat, lon]. */
export type Line = [number, number][];

/** Great-circle distance in meters between a [lat, lon] and a place. */
export function distanceMeters(from: [number, number], to: { lat: number; lon: number }): number {
  const rad = (degrees: number) => (degrees * Math.PI) / 180;
  const dLat = rad(to.lat - from[0]);
  const dLon = rad(to.lon - from[1]);
  const a =
    Math.sin(dLat / 2) ** 2 + Math.cos(rad(from[0])) * Math.cos(rad(to.lat)) * Math.sin(dLon / 2) ** 2;
  return 2 * EARTH_RADIUS_M * Math.asin(Math.sqrt(a));
}

/** Cuts a planned line at the point that is closest to the vehicle: what it drove, and what is left. */
export function cutAt(line: Line, [lat, lon]: [number, number]): { done: Line; rest: Line } {
  const far = line.map((point) => distanceMeters(point, { lat, lon }));
  const here = far.indexOf(Math.min(...far));
  return { done: line.slice(0, here + 1), rest: line.slice(here) };
}
