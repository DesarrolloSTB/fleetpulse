import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { AppShell } from "./AppShell";

vi.stubGlobal("matchMedia", () => ({ matches: false, addEventListener: vi.fn(), removeEventListener: vi.fn() }));

const renderShell = () =>
  render(
    <AppShell
      menu={[{ id: "map", label: "Live map", icon: "map.svg" }]}
      page="map"
      onNavigate={vi.fn()}
      userName="Ana Torres"
      userDetail="Account admin"
      onSignOut={vi.fn()}
    >
      page
    </AppShell>,
  );
const toggle = () => screen.getByRole("button", { name: /Collapse menu|Show the names/ });

afterEach(() => {
  cleanup();
  localStorage.clear();
});

it("shrinks the menu to its icons, keeps their names and remembers it (FTW-248)", () => {
  renderShell();
  expect(toggle().getAttribute("aria-expanded")).toBe("true");
  fireEvent.click(toggle());

  cleanup();
  renderShell();
  expect(toggle().getAttribute("aria-expanded")).toBe("false");
  expect(screen.getByRole("button", { name: "Live map" }).title).toBe("Live map");
  expect(screen.getByRole("button", { name: "Logout" })).toBeTruthy();
});
