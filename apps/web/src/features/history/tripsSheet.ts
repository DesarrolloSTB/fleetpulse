import type { Place } from "../../model/trips";
import { TRIP_TEXTS } from "../trips/texts";
import { FILE_TEXTS } from "./dialogTexts";
import { bold, day, dayOf, duration, km, minutesBetween, positionKey, sheet, sum, text, time, type History } from "./sheet";

/** One row per trip from A to B, the oldest first. */
export function tripsSheet(history: History) {
  const t = FILE_TEXTS[history.language];
  const { withoutCustomer, states } = TRIP_TEXTS[history.language];
  const place = (at: Place) => text(at.name || history.streets.get(positionKey(at)));
  const trips = history.vehicles
    .flatMap(({ plate, trips }) => trips.map((trip) => ({ plate, trip, minutes: minutesBetween(trip.startedAt, trip.arrivedAt) })))
    .sort((a, b) => Date.parse(a.trip.startedAt!) - Date.parse(b.trip.startedAt!));

  return sheet(t.trips, history, {
    about: t.onlyTrips,
    titles: [t.date, t.vehicle, t.driver, t.customer, t.from, t.to, t.left, t.arrived, t.time, t.stopped, "km", t.state],
    rows: trips.map(({ plate, trip, minutes }) => [
      day(dayOf(trip.startedAt), t.dayFormat),
      bold(text(plate)),
      text(trip.driverName),
      text(trip.customerName || withoutCustomer),
      place(trip.origin),
      place(trip.destination),
      time(trip.startedAt),
      time(trip.arrivedAt),
      duration(minutes),
      duration(trip.stoppedMinutes),
      km(trip.distanceKm),
      text(states[trip.status]),
    ]),
    total: [
      text(t.total), null, null, text(t.tripCount(trips.length)), null, null, null, null,
      duration(sum(trips.map(({ minutes }) => minutes))),
      duration(sum(trips.map(({ trip }) => trip.stoppedMinutes))),
      km(sum(trips.map(({ trip }) => trip.distanceKm))),
      null,
    ],
  });
}
