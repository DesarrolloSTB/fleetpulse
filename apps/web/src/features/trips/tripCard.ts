import { ApiError } from "../../services/apiClient";
import type { Trip } from "../../model/trips";

const EARTH_RADIUS_M = 6_371_000;
const FAR_METERS = 200;

export function errorMessage(error: unknown): string {
  switch (error instanceof ApiError ? error.code : undefined) {
    case "TRIP_NOT_FOUND":
      return "This trip could not be found.";
    case "INVALID_TRIP_STATUS":
      return "The trip status changed. Refresh and try again.";
    case "VEHICLE_HAS_ACTIVE_TRIP":
      return "This vehicle already has an active trip.";
    case "ACCOUNT_READ_ONLY":
      return "Your account is read-only until the payment is made.";
    default:
      return "Could not update the trip. Try again.";
  }
}

/** Great-circle distance in meters between a live [lat, lon] and a place. */
export function distanceMeters(from: [number, number], to: { lat: number; lon: number }): number {
  const rad = (degrees: number) => (degrees * Math.PI) / 180;
  const dLat = rad(to.lat - from[0]);
  const dLon = rad(to.lon - from[1]);
  const a =
    Math.sin(dLat / 2) ** 2 + Math.cos(rad(from[0])) * Math.cos(rad(to.lat)) * Math.sin(dLon / 2) ** 2;
  return 2 * EARTH_RADIUS_M * Math.asin(Math.sqrt(a));
}

/** The ACTIVE trip of the vehicle, or else its earliest PLANNED trip. */
export function tripFor(trips: Trip[], vehicleId: string): Trip | undefined {
  const mine = trips.filter((trip) => trip.vehicleId === vehicleId);
  const byCreation = (a: Trip, b: Trip) => Date.parse(a.createdAt) - Date.parse(b.createdAt);
  return mine.find((trip) => trip.status === "ACTIVE") ?? mine.filter((trip) => trip.status === "PLANNED").sort(byCreation)[0];
}

/** Warning shown in the arrival confirmation when the vehicle is more than 200 m away. */
export function farWarning(trip: Trip, position: [number, number] | null): string | null {
  if (trip.status !== "ACTIVE" || position === null) return null;
  const meters = distanceMeters(position, trip.destination);
  return meters > FAR_METERS ? `You are about ${(meters / 1000).toFixed(1)} km from the destination` : null;
}
