export type VehicleType = "CAR" | "PICKUP" | "TRUCK" | "BUS" | "MOTORCYCLE";

/** Class that draws the silhouette of a vehicle type; the colors come from the text around it. */
export const vehicleIconClass = (type: VehicleType) => `fp-icon fp-vehicle-icon fp-vehicle-icon--${type.toLowerCase()}`;

export function VehicleIcon({ type }: { type: VehicleType }) {
  return <span className={vehicleIconClass(type)} aria-hidden="true" />;
}
