import { expect, it } from "vitest";
import { vehiclePin } from "./vehiclePin";

it("draws the type, the state and its symbol, so the color is never alone", () => {
  const { html } = vehiclePin("TRUCK", "parked");
  expect(html).toContain('class="fp-pin fp-pin--parked"');
  expect(html).toContain("fp-vehicle-icon--truck");
  expect(html).toContain("■");
  expect(vehiclePin("CAR", "normal", true).html).toContain("fp-pin--selected");
});
