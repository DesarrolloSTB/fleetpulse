import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { MapSheet } from "./MapSheet";

afterEach(cleanup);

it("starts in the middle, and again only when it shows another thing", () => {
  vi.spyOn(HTMLElement.prototype, "offsetTop", "get").mockReturnValue(240);
  const { rerender } = render(<MapSheet map={null} label="Vehicles" view="list">list</MapSheet>);
  const sheet = screen.getByRole("region", { name: "Vehicles" }).parentElement!;
  expect(sheet.scrollTop).toBe(240);

  sheet.scrollTop = 500;
  rerender(<MapSheet map={null} label="Vehicles" view="list">more list</MapSheet>);
  expect(sheet.scrollTop).toBe(500);

  rerender(<MapSheet map={null} label="Vehicle" view="1">one vehicle</MapSheet>);
  expect(sheet.scrollTop).toBe(240);
});
