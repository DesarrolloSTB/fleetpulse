import type { Place } from "../../model/trips";
import { TRIP_TEXTS } from "../trips/texts";
import { bold, day, dayOf, duration, km, minutesBetween, positionKey, sheet, sum, text, time, type History } from "./sheet";

/** One row per trip from A to B, the oldest first. */
export function tripsSheet(history: History) {
  const place = (at: Place) => text(at.name || history.streets.get(positionKey(at)));
  const trips = history.vehicles
    .flatMap(({ plate, trips }) => trips.map((trip) => ({ plate, trip, minutes: minutesBetween(trip.startedAt, trip.arrivedAt) })))
    .sort((a, b) => Date.parse(a.trip.startedAt!) - Date.parse(b.trip.startedAt!));

  return sheet("Trips", history, {
    about: " · The kilometers are only the ones inside a trip",
    titles: ["Date", "Vehicle", "Driver", "Customer", "From", "To", "Left", "Arrived", "Time", "Stopped", "km", "State"],
    rows: trips.map(({ plate, trip, minutes }) => [
      day(dayOf(trip.startedAt)),
      bold(text(plate)),
      text(trip.driverName),
      text(trip.customerName || "Without customer"),
      place(trip.origin),
      place(trip.destination),
      time(trip.startedAt),
      time(trip.arrivedAt),
      duration(minutes),
      duration(trip.stoppedMinutes),
      km(trip.distanceKm),
      text(TRIP_TEXTS.en.states[trip.status]),
    ]),
    total: [
      text("Total"), null, null, text(`${trips.length} ${trips.length === 1 ? "trip" : "trips"}`), null, null, null, null,
      duration(sum(trips.map(({ minutes }) => minutes))),
      duration(sum(trips.map(({ trip }) => trip.stoppedMinutes))),
      km(sum(trips.map(({ trip }) => trip.distanceKm))),
      null,
    ],
  });
}
