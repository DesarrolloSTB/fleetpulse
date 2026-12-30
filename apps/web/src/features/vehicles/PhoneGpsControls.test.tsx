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
    link: vi.fn(), unlink: vi.fn(), start: vi.fn(), stop: vi.fn(), askBattery: vi.fn(), openAutostart: vi.fn(),
    ...overrides,
  };
  vi.mocked(usePhoneGps).mockReturnValue(gps);
  const { container } = render(<LanguageProvider><PhoneGpsControls vehicleId="v1" plate="ABC-123" hasGps={hasGps} /></LanguageProvider>);
  return { gps, container };
}

const click = (name: string) => fireEvent.click(screen.getByRole("button", { name }));
const toggle = () => screen.getByRole("switch") as HTMLInputElement;
const linked = (state: "idle" | "collecting", plate = "ABC-123") => ({ status: { linked: true, plate, state } });

it("renders nothing when unavailable", () => {
  expect(show({ available: false }).container.firstChild).toBeNull();
});

it("links the selected vehicle only after confirmation", () => {
  const { gps } = show();
  fireEvent.click(toggle());
  expect(screen.getByText(/This phone will send the location of ABC-123/)).toBeTruthy();
  click("Cancel");
  expect(gps.link).not.toHaveBeenCalled();
  fireEvent.click(toggle());
  click("Use this phone");
  expect(gps.link).toHaveBeenCalledExactlyOnceWith("v1", "ABC-123");
});

it("says whose phone stops, and waits for that answer (FTW-344)", () => {
  vi.mocked(useLinkedPhone).mockReturnValue({ owner: undefined, asking: true });
  show();
  expect(toggle().disabled).toBe(true);
  cleanup();

  vi.mocked(useLinkedPhone).mockReturnValue({ owner: "Carlos M.", asking: false });
  show();
  fireEvent.click(toggle());
  expect(useLinkedPhone).toHaveBeenLastCalledWith("v1", true);
  expect(screen.getByRole("alert").textContent).toBe("The phone of Carlos M. is linked to ABC-123 now. It stops if you continue.");
  vi.mocked(useLinkedPhone).mockReturnValue({ owner: undefined, asking: false });
});

it("starts again without a question, and asks before unlinking", () => {
  const { gps } = show(linked("idle"));
  expect(toggle().checked).toBe(false);
  expect(screen.getByText("Paused: it is not sending")).toBeTruthy();
  fireEvent.click(toggle());
  expect(gps.start).toHaveBeenCalledOnce();
  click("Unlink this phone");
  expect(gps.unlink).not.toHaveBeenCalled();
  fireEvent.click(screen.getAllByRole("button", { name: "Unlink this phone" }).at(-1)!);
  expect(gps.unlink).toHaveBeenCalledOnce();
});

it("shows that this phone is the GPS and stops with the switch", () => {
  const { gps } = show(linked("collecting"));
  expect(toggle().checked).toBe(true);
  expect(screen.getByText("Sending the location")).toBeTruthy();
  fireEvent.click(toggle());
  expect(gps.stop).toHaveBeenCalledOnce();
});

it("names the other plate and tells that the GPS of the vehicle stays", () => {
  show(linked("collecting", "XYZ-456"), true);
  expect(toggle().checked).toBe(false);
  expect(screen.getByText("It is linked to XYZ-456 now")).toBeTruthy();
  expect(screen.queryByRole("button", { name: "Unlink this phone" })).toBeNull();
  fireEvent.click(toggle());
  expect(screen.getByText(/The GPS of ABC-123 stays/)).toBeTruthy();
});

it("shows the error in plain words and disables the switch while busy", () => {
  show({ error: "LOCATION_OFF: Turn on location services", busy: true });
  expect(screen.getByRole("alert").textContent).toBe("Turn on location services");
  expect(toggle().disabled).toBe(true);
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

it("tells that Android can pause the location, before the setting of the maker (FTW-359)", () => {
  const { gps } = show({ status: { linked: true, plate: "ABC-123", state: "collecting", needsBattery: true, needsAutostart: true } });
  expect(screen.getByText(/Android can pause the location/)).toBeTruthy();
  expect(screen.queryByText(/closes apps to save battery/)).toBeNull();
  click("Allow");
  expect(gps.askBattery).toHaveBeenCalledOnce();
  cleanup();
  show({ status: { linked: true, plate: "ABC-123", state: "collecting", needsBattery: false } });
  expect(screen.queryByText(/Android can pause the location/)).toBeNull();
});
