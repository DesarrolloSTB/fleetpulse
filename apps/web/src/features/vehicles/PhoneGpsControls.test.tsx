import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { LanguageProvider } from "../shared/language";
import { PhoneGpsControls } from "./PhoneGpsControls";
import { useLinkedPhone } from "./useLinkedPhone";
import { usePhoneGps } from "./usePhoneGps";

vi.mock("./usePhoneGps");
vi.mock("./useLinkedPhone", () => ({ useLinkedPhone: vi.fn(() => ({ owner: undefined, asking: false })) }));
afterEach(() => {
  cleanup();
  localStorage.clear();
});

function show(overrides: Partial<ReturnType<typeof usePhoneGps>> = {}, hasGps = false) {
  const gps: ReturnType<typeof usePhoneGps> = {
    available: true, busy: false, error: null,
    status: { linked: false, plate: null, state: "idle" },
    link: vi.fn(), unlink: vi.fn(), start: vi.fn(), stop: vi.fn(), openAutostart: vi.fn(),
    ...overrides,
  };
  vi.mocked(usePhoneGps).mockReturnValue(gps);
  const { container } = render(<LanguageProvider><PhoneGpsControls vehicleId="v1" plate="ABC-123" hasGps={hasGps} /></LanguageProvider>);
  return { gps, container };
}

const click = (name: string) => fireEvent.click(screen.getByRole("button", { name }));

it("renders nothing when unavailable", () => {
  expect(show({ available: false }).container.firstChild).toBeNull();
});

it("links the selected vehicle only after confirmation", () => {
  const { gps } = show();
  click("Use this phone as GPS");
  expect(screen.getByText("This phone will be the GPS of ABC-123.")).toBeTruthy();
  click("Cancel");
  expect(gps.link).not.toHaveBeenCalled();
  click("Use this phone as GPS");
  click("Confirm");
  expect(gps.link).toHaveBeenCalledExactlyOnceWith("v1", "ABC-123");
});

it("says whose phone stops, and waits for that answer (FTW-344)", () => {
  vi.mocked(useLinkedPhone).mockReturnValue({ owner: undefined, asking: true });
  const { gps } = show();
  click("Use this phone as GPS");
  click("Confirm");
  expect(gps.link).not.toHaveBeenCalled();
  cleanup();

  vi.mocked(useLinkedPhone).mockReturnValue({ owner: "Carlos M.", asking: false });
  show();
  click("Use this phone as GPS");
  expect(useLinkedPhone).toHaveBeenLastCalledWith("v1", true);
  expect(screen.getByRole("alert").textContent).toBe("The phone of Carlos M. is linked to ABC-123 now. It stops if you continue.");
  vi.mocked(useLinkedPhone).mockReturnValue({ owner: undefined, asking: false });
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

it("names the other plate and tells that the GPS of the vehicle stays", () => {
  show({ status: { linked: true, plate: "XYZ-456", state: "idle" } }, true);
  expect(screen.getByText("This phone is linked to XYZ-456")).toBeTruthy();
  click("Use this phone as GPS");
  expect(screen.getByText(/The GPS of ABC-123 stays/)).toBeTruthy();
});

it("shows the error in plain words and disables the action while busy", () => {
  show({ error: "LOCATION_OFF: Turn on location services", busy: true });
  expect(screen.getByRole("alert").textContent).toBe("Turn on location services");
  expect(screen.getByRole("button", { name: "Use this phone as GPS" }).hasAttribute("disabled")).toBe(true);
});

it.each([
  ["LOCATION_OFF: Turn on location services", "Activa la ubicación del teléfono"],
  ["Vehicle not available", "Vehículo no disponible"],
  ["Link failed with status 500", "El GPS del teléfono tuvo un problema. Intenta de nuevo."],
])("says %s in Spanish", (error, text) => {
  localStorage.setItem("fleetpulse-language", "es");
  show({ error });
  expect(screen.getByRole("alert").textContent).toBe(text);
});

it("asks for the setting of the maker only on the phones that need it", () => {
  const { gps } = show({ status: { linked: true, plate: "ABC-123", state: "idle", needsAutostart: true } });
  expect(screen.getByText(/closes apps to save battery/)).toBeTruthy();
  click("Open the setting");
  expect(gps.openAutostart).toHaveBeenCalledOnce();
  cleanup();
  show({ status: { linked: true, plate: "ABC-123", state: "idle", needsAutostart: false } });
  expect(screen.queryByText(/closes apps to save battery/)).toBeNull();
});
