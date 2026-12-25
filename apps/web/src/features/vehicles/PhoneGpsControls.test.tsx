import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { PhoneGpsControls } from "./PhoneGpsControls";
import { usePhoneGps } from "./usePhoneGps";

vi.mock("./usePhoneGps");
afterEach(cleanup);

function show(overrides: Partial<ReturnType<typeof usePhoneGps>> = {}) {
  const gps: ReturnType<typeof usePhoneGps> = {
    available: true, busy: false, error: null,
    status: { linked: false, plate: null, state: "idle" },
    link: vi.fn(), unlink: vi.fn(), start: vi.fn(), stop: vi.fn(),
    ...overrides,
  };
  vi.mocked(usePhoneGps).mockReturnValue(gps);
  const { container } = render(<PhoneGpsControls vehicleId="v1" plate="ABC-123" />);
  return { gps, container };
}

const click = (name: string) => fireEvent.click(screen.getByRole("button", { name }));

it("renders nothing when unavailable", () => {
  expect(show({ available: false }).container.firstChild).toBeNull();
});

it("links the selected vehicle only after confirmation", () => {
  const { gps } = show();
  click("Use this phone as GPS");
  expect(screen.getByText("This phone will replace the current GPS device for ABC-123.")).toBeTruthy();
  click("Cancel");
  expect(gps.link).not.toHaveBeenCalled();
  click("Use this phone as GPS");
  click("Confirm");
  expect(gps.link).toHaveBeenCalledExactlyOnceWith("v1", "ABC-123");
});

it("starts tracking and confirms before unlinking", () => {
  const { gps } = show({ status: { linked: true, plate: "ABC-123", state: "idle" } });
  click("Start");
  expect(gps.start).toHaveBeenCalledOnce();
  click("Unlink this phone");
  expect(gps.unlink).not.toHaveBeenCalled();
  click("Confirm");
  expect(gps.unlink).toHaveBeenCalledOnce();
});

it("shows the tracking plate and stops collection", () => {
  const { gps } = show({ status: { linked: true, plate: "ABC-123", state: "collecting" } });
  expect(screen.getByText("Tracking ABC-123 on this phone")).toBeTruthy();
  click("Stop");
  expect(gps.stop).toHaveBeenCalledOnce();
});

it("names the other plate and offers to replace the selected vehicle's GPS", () => {
  show({ status: { linked: true, plate: "XYZ-456", state: "idle" } });
  expect(screen.getByText("This phone is linked to XYZ-456")).toBeTruthy();
  click("Use this phone as GPS");
  expect(screen.getByText(/replace the current GPS device for ABC-123/)).toBeTruthy();
});

it("shows the error in plain words and disables the action while busy", () => {
  show({ error: "LOCATION_OFF: Turn on location services", busy: true });
  expect(screen.getByRole("alert").textContent).toBe("Turn on location services");
  expect(screen.getByRole("button", { name: "Use this phone as GPS" }).hasAttribute("disabled")).toBe(true);
});

it("asks for Autostart only on the phones that need it", () => {
  show({ status: { linked: true, plate: "ABC-123", state: "idle", needsAutostart: true } });
  expect(screen.getByText(/turn on Autostart/)).toBeTruthy();
  cleanup();
  show({ status: { linked: true, plate: "ABC-123", state: "idle", needsAutostart: false } });
  expect(screen.queryByText(/turn on Autostart/)).toBeNull();
});
