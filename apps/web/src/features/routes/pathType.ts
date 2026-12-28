import type { CalculationType, SavedRoute } from "../../model/trips";
import type { Vehicle } from "../../model/vehicle";
import type { Language } from "../shared/language";
import { ROUTE_TEXTS } from "./texts";

/** A truck cannot use every road: Quito → Cuenca is 567 km for a truck and 457 km for a car. The others go anywhere. */
export const pathTypeOf = (vehicle?: Pick<Vehicle, "type">): CalculationType => (vehicle?.type === "TRUCK" ? "TRUCK" : "CAR");

/** A car can use the path of a truck, but not the other way around. */
export const canUse = (needed: CalculationType, route: Pick<SavedRoute, "calculationType">) =>
  needed !== "TRUCK" || route.calculationType === "TRUCK";

/** What to know when the server gives another kind of path, because a service did not answer (ADR-013). */
export function fallbackWarning(asked: CalculationType, used: CalculationType, language: Language = "en"): string | null {
  if (asked === used) return null;
  const { onlyCars, onlyLine } = ROUTE_TEXTS[language];
  return used === "CAR" ? onlyCars : onlyLine;
}
