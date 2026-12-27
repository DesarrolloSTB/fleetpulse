import { distanceMeters, type Line } from "@fleetpulse/ui";
import type { LineString } from "../../model/trips";

export { cutAt, distanceMeters, type Line } from "@fleetpulse/ui";

/** GeoJSON has the longitude first, and Leaflet the latitude. */
export const toLine = (geometry?: LineString): Line => (geometry?.coordinates ?? []).map(([lon = 0, lat = 0]) => [lat, lon]);

export const lineKm = (line: Line) =>
  line.slice(1).reduce((km, [lat, lon], index) => km + distanceMeters(line[index]!, { lat, lon }) / 1000, 0);
