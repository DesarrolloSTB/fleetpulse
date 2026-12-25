// Price of the calculator. The server draws the first result and the browser the next ones.
import type { Plan } from "./types";

export type PlanPrices = Pick<Plan, "pricePerVehicle" | "gpsPricePerVehicle" | "maxVehicles">;

/** Monthly price of a plan. A plan has a maximum, so more vehicles than that are not counted. */
export function estimate(plan: PlanPrices, wanted: number, useGps: boolean) {
  const vehicles = Math.min(wanted, Number(plan.maxVehicles));
  return { vehicles, monthly: vehicles * Number(useGps ? plan.gpsPricePerVehicle : plan.pricePerVehicle) };
}
