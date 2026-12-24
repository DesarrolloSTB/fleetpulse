import type { Vehicle } from "../../model/vehicle";

/** Class that draws the silhouette of a vehicle type; the colors come from the text around it. */
export const vehicleIconClass = (type: Vehicle["type"]) => `fp-icon fp-vehicle-icon fp-vehicle-icon--${type.toLowerCase()}`;

export function VehicleIcon({ type }: { type: Vehicle["type"] }) {
  return <span className={vehicleIconClass(type)} aria-hidden="true" />;
}
