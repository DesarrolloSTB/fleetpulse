import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Role } from "../../auth/useSession";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { VehicleDetailPanel } from "./VehicleDetailPanel";

const row = (over: Partial<VehicleRow> = {}): VehicleRow => ({
  id: "1",
  plate: "PBA-1234",
  model: "Toyota Hilux",
  deviceType: "COBAN",
  status: "online",
  speed: "43 km/h",
  lastPosition: "10/12/26, 10:05 AM",
  position: [-2.19, -79.88],
  ignition: null,
  ...over,
});

function renderPanel(over: Partial<VehicleRow> = {}, role: Role | null = "ACCOUNT_ADMIN") {
  const onClose = vi.fn();
  render(<VehicleDetailPanel row={row(over)} role={role} onClose={onClose} />);
  return { onClose };
}

describe("VehicleDetailPanel", () => {
  afterEach(cleanup);

  it("shows the vehicle with its status and its data", () => {
    renderPanel();

    expect(screen.getByRole("heading", { name: "PBA-1234" })).toBeTruthy();
    const facts = screen.getAllByRole("definition").map((dd) => dd.textContent);
    expect(facts).toEqual(["Toyota Hilux", "COBAN", "43 km/h", "10/12/26, 10:05 AM", "Not available"]);
    expect(screen.getByText("Online").closest(".fp-badge--online")?.textContent).toBe("●Online");
  });

  it.each([
    [true, "On"],
    [false, "Off"],
    [null, "Not available"],
  ])("shows the engine %s as %s", (ignition, text) => {
    renderPanel({ ignition });

    expect(screen.getByText("Engine").nextElementSibling?.textContent).toBe(text);
  });

  it("closes the panel with its close button", () => {
    const { onClose } = renderPanel();
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(onClose).toHaveBeenCalledOnce();
  });

  it("offers the four placeholders to an admin", () => {
    renderPanel();
    for (const name of ["Share", "History", "Alerts", "Statistics"]) {
      expect(screen.getByRole("button", { name }).hasAttribute("disabled")).toBe(true);
    }
  });

  it("hides History and Statistics from a driver", () => {
    renderPanel({}, "DRIVER");

    expect(screen.getByRole("button", { name: "Share" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Alerts" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "History" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Statistics" })).toBeNull();
  });
});
