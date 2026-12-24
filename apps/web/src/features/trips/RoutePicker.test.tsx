import { useState } from "react";
import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, expect, it } from "vitest";
import { RoutePicker, toRow } from "./RoutePicker";
import { savedRoutes } from "./tripFixtures";

function Form() {
  const [value, onChange] = useState(() => [toRow({ routeId: "r1", reverse: false })]);
  return <RoutePicker value={value} onChange={onChange} routes={savedRoutes} customers={[]} />;
}

afterEach(cleanup);

it("adds, reorders and removes rows with their selected route and direction", () => {
  render(<Form />);
  const click = (name: string) => fireEvent.click(screen.getByRole("button", { name }));
  click("Add route");
  const second = screen.getByRole("group", { name: "Route 2" });
  fireEvent.change(within(second).getByLabelText("Saved route"), { target: { value: "r2" } });
  fireEvent.click(within(second).getByLabelText("Opposite direction"));
  click("Move route 2 up");
  expect(screen.getByRole("group", { name: "Route 1" })).toBe(second);
  expect(within(second).getByLabelText<HTMLInputElement>("Opposite direction").checked).toBe(true);
  click("Move route 1 down");
  click("Remove route 1");
  expect(screen.getByLabelText<HTMLSelectElement>("Saved route").value).toBe("r2");
  expect(screen.getByRole<HTMLButtonElement>("button", { name: "Move route 1 down" }).disabled).toBe(true);
});

it("limits the list to twenty routes", () => {
  render(<Form />);
  const add = screen.getByRole<HTMLButtonElement>("button", { name: "Add route" });
  for (let i = 1; i < 20; i++) fireEvent.click(add);
  expect(add.disabled).toBe(true);
  fireEvent.click(screen.getByRole("button", { name: "Remove route 20" }));
  expect(add.disabled).toBe(false);
});
