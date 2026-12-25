import { describe, expect, it } from "vitest";
import seed from "../../cms/data/seed.json";
import { estimate, hasPrices } from "../src/lib/estimate";

const [personal, fleet, business] = seed.collections.plan;

describe("estimate", () => {
  // Prices approved for each plan: phone and GPS, per vehicle per month.
  it.each([
    [personal, false, 4],
    [personal, true, 8],
    [fleet, false, 8],
    [fleet, true, 12],
    [business, false, 11],
    [business, true, 15],
  ])("multiplies the price of the plan by the vehicles", (plan, useGps, price) => {
    expect(estimate(plan, 2, useGps)).toEqual({ vehicles: 2, monthly: 2 * price });
  });

  it("does not count more vehicles than the plan allows", () => {
    expect(estimate(personal, 10, false)).toEqual({ vehicles: 3, monthly: 12 });
  });

  it("accepts the decimals that Strapi returns as text", () => {
    expect(estimate({ pricePerVehicle: "7.50", gpsPricePerVehicle: "9", maxVehicles: 5 }, 2, false).monthly).toBe(15);
  });
});

describe("hasPrices", () => {
  it("accepts the plans with a maximum and both prices", () => {
    expect([personal, fleet, business].every(hasPrices)).toBe(true);
  });

  it.each([{ maxVehicles: null }, { pricePerVehicle: null }, { gpsPricePerVehicle: null }])("refuses a plan with %o", (empty) => {
    expect(hasPrices({ ...fleet, ...empty })).toBe(false);
  });
});
