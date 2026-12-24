import { render, screen } from "@testing-library/react";
import { expect, it } from "vitest";
import { Wordmark } from "./Wordmark";

it("says the name of the product to a screen reader", () => {
  render(<Wordmark />);
  expect(screen.getByRole("img", { name: "FleetPulse" })).toBeTruthy();
});
