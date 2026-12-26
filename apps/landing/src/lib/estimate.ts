// Price of the calculator. The server draws the first result and the browser the next ones.
import type { Plan } from "./types";

export type PlanPrices = Pick<Plan, "pricePerVehicle" | "gpsPricePerVehicle" | "maxVehicles">;

/** False when the CMS has no maximum or no price for the plan: the calculator would show "0 of null" and $0. */
export const hasPrices = (plan: PlanPrices) =>
  [plan.pricePerVehicle, plan.gpsPricePerVehicle, plan.maxVehicles].every((value) => Number(value) > 0);

/** Monthly price of a plan. A plan has a maximum, so more vehicles than that are not counted. */
export function estimate(plan: PlanPrices, wanted: number, useGps: boolean) {
  const vehicles = Math.min(wanted, Number(plan.maxVehicles));
  return { vehicles, monthly: vehicles * Number(useGps ? plan.gpsPricePerVehicle : plan.pricePerVehicle) };
}
