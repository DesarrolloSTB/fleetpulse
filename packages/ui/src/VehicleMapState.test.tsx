import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { VehicleMapState } from "./VehicleMapState";

describe("VehicleMapState", () => {
  afterEach(cleanup);

  it.each([
    ["normal", "●", "Online"],
    ["stopped", "Ⅱ", "Tracking stopped"],
    ["parked", "■", "Parked"],
    ["no-signal", "○", "No signal"],
    ["speeding", "▲", "Speeding"],
    ["engine-on", "▶", "Engine on"],
    ["sos", "!", "SOS"],
  ] as const)("renders class, icon and text for %s", (state, icon, text) => {
    const { container } = render(<VehicleMapState state={state} />);
    const marker = container.firstElementChild!;

    expect(marker.className).toBe(`fp-map-state fp-map-state--${state}`);
    expect(marker.textContent).toBe(`${icon}${text}`);
    expect(screen.getByText(icon).getAttribute("aria-hidden")).toBe("true");
  });

  it("keeps the state name in the accessible text when a custom label is provided", () => {
    const { container } = render(<VehicleMapState state="speeding" label="115 km/h" />);

    expect(container.textContent).toContain("Speeding");
    expect(container.textContent).toContain("115 km/h");
    expect(screen.getByText("▲").getAttribute("aria-hidden")).toBe("true");
  });

  it("includes both state name and custom label in aria-label when showLabel is false", () => {
    render(<VehicleMapState state="speeding" showLabel={false} label="115 km/h" />);

    const marker = screen.getByRole("img", { name: "Speeding: 115 km/h" });
    expect(marker.textContent).toBe("▲");
    expect(screen.getByText("▲").getAttribute("aria-hidden")).toBe("true");
  });

  it("speaks Spanish, also in the accessible text of a custom label", () => {
    const { container } = render(<VehicleMapState state="normal" label="Detenido" language="es" />);

    expect(container.textContent).toBe("●En línea: Detenido");
  });
});
