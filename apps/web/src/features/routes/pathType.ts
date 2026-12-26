import type { CalculationType, SavedRoute } from "../../model/trips";
import type { Vehicle } from "../../model/vehicle";

export const PATH_LABELS: Record<CalculationType, string> = {
  TRUCK: "For trucks",
  CAR: "For cars",
  STRAIGHT_LINE: "Straight line",
};

/** A truck cannot use every road: Quito → Cuenca is 567 km for a truck and 457 km for a car. The others go anywhere. */
export const pathTypeOf = (vehicle?: Pick<Vehicle, "type">): CalculationType => (vehicle?.type === "TRUCK" ? "TRUCK" : "CAR");

/** A car can use the path of a truck, but not the other way around. */
export const canUse = (needed: CalculationType, route: Pick<SavedRoute, "calculationType">) =>
  needed !== "TRUCK" || route.calculationType === "TRUCK";

/** What to know when the server gives another kind of path, because a service did not answer (ADR-013). */
export function fallbackWarning(asked: CalculationType, used: CalculationType): string | null {
  if (asked === used) return null;
  return used === "CAR"
    ? "The truck service did not answer, so this path is for cars. Check it before a truck uses it."
    : "The route service did not answer, so this is only a straight line.";
}
