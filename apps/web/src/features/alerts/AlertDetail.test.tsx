import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Alert } from "../../model/alert";
import type { Role } from "../../model/user";
import type { Vehicle } from "../../model/vehicle";
import { AlertDetail } from "./AlertDetail";

vi.mock("../sos/AttendDialog", () => ({ AttendDialog: () => <p>Attend the SOS</p> }));

const vehicle: Vehicle = {
  id: "v1", plate: "PBA-1234", type: "TRUCK", model: "Hino", device: { type: "GT06" }, driverName: "Carlos M.", driverPhone: "099 000 0000",
};
// 10 PM of October 11 in Ecuador.
const speed: Alert = {
  id: "a1", vehicleId: "v1", type: "OVER_SPEED", value: "82 km/h", startedAt: "2026-10-12T03:00:00Z", lat: -0.2, lon: -78.5, positionAt: "2026-10-12T02:59:00Z",
};
const sos: Alert = { id: "s1", vehicleId: "v1", type: "SOS", startedAt: "2026-10-12T03:00:00Z" };
const onNavigate = vi.fn();
const show = (alert: Alert, role: Role = "ACCOUNT_ADMIN") =>
  render(<AlertDetail accessToken="t" alert={alert} vehicle={vehicle} role={role} onNavigate={onNavigate} onClose={vi.fn()} />);
const has = (role: "link" | "button", name: string) => screen.queryByRole(role, { name }) !== null;

describe("AlertDetail", () => {
  afterEach(() => {
    cleanup();
    vi.clearAllMocks();
  });

  it("says what, who, when and where, and opens the route of that day in Ecuador", () => {
    show(speed);
    for (const text of ["82 km/h", "PBA-1234", "Carlos M.", "Oct 11, 2026, 10:00 PM", "Still open", "-0.20000, -78.50000 (Oct 11, 2026, 9:59 PM)"]) {
      expect(screen.getByText(text)).toBeTruthy();
    }
    expect(screen.getByRole("link", { name: "Call driver" }).getAttribute("href")).toBe("tel:0990000000");
    expect(has("link", "Call 911")).toBe(false);
    fireEvent.click(screen.getByRole("button", { name: "See the route" }));
    expect(onNavigate).toHaveBeenCalledExactlyOnceWith("history", "v1", "2026-10-11");
  });

  it.each([
    ["ACCOUNT_ADMIN", true, true, true],
    ["VEHICLE_OWNER", false, true, true],
    // The driver has no history and does not call themselves.
    ["DRIVER", false, false, false],
  ] as const)("gives %s the right actions of an open SOS", (role, attend, call, route) => {
    show(sos, role);
    expect(screen.getByText("Location not available")).toBeTruthy();
    expect(has("link", "Call 911")).toBe(true);
    expect(has("button", "Mark as attended")).toBe(attend);
    expect(has("link", "Call driver")).toBe(call);
    expect(has("button", "See the route")).toBe(route);
  });

  it("attends an open SOS, but not a closed one", () => {
    show(sos);
    fireEvent.click(screen.getByRole("button", { name: "Mark as attended" }));
    expect(screen.getByText("Attend the SOS")).toBeTruthy();
    cleanup();
    show({ ...sos, closedAt: "2026-10-12T03:10:00Z" });
    expect(has("button", "Mark as attended")).toBe(false);
    expect(has("link", "Call 911")).toBe(false);
  });
});
