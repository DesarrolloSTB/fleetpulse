import type { Place } from "../../model/trips";

const dates = new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: "short" });

export const timeLabel = (value: string) => dates.format(new Date(value));

export const placeLabel = (place: Place | null) =>
  place ? (place.name ?? `${place.lat.toFixed(5)}, ${place.lon.toFixed(5)}`) : "Not set";
