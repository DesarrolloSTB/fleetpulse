import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import type { Page } from "./menu";
import { PhoneShell } from "./PhoneShell";

afterEach(cleanup);

const show = (page: Page, title: string) =>
  render(
    <PhoneShell title={title} menu={[]} page={page} onNavigate={vi.fn()}>
      <p>Content</p>
    </PhoneShell>,
  );

it("shows the name of the product on the page of the vehicle", () => {
  show("map", "My vehicle");
  expect(screen.getByRole("img", { name: "FleetPulse" })).toBeTruthy();
  expect(screen.getByRole("heading", { level: 1, name: "My vehicle" }).className).toBe("fp-sr-only");
});

it("shows the title of the other pages one time", () => {
  show("alerts", "Alerts");
  expect(screen.queryByRole("img", { name: "FleetPulse" })).toBeNull();
  expect(screen.getByRole("heading", { level: 1, name: "Alerts" }).className).toBe("");
});
