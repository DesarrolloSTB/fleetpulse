import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { useMapCredit } from "./useMapCredit";

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

/** Leaflet puts the credit in the map as HTML. */
function Credit() {
  return <div dangerouslySetInnerHTML={{ __html: useMapCredit("Map credits") }} />;
}

function show(phone: boolean) {
  vi.stubGlobal("matchMedia", () => ({ matches: phone, addEventListener: () => {}, removeEventListener: () => {} }));
  render(<Credit />);
  return screen.getByRole<HTMLDetailsElement>("group");
}

it("opens and closes with the button on a phone (FTW-291)", () => {
  const credit = show(true);
  const button = screen.getByLabelText("Map credits");
  expect(credit.open).toBe(false);
  fireEvent.click(button);
  expect(credit.open).toBe(true);
  fireEvent.click(button);
  expect(credit.open).toBe(false);
});

it("is always open on a computer, and its link opens outside the app", () => {
  expect(show(false).open).toBe(true);
  const link = screen.getByRole("link", { name: "OpenStreetMap" });
  expect(link.getAttribute("href")).toBe("https://www.openstreetmap.org/copyright");
  expect(link.getAttribute("target")).toBe("_blank");
});
