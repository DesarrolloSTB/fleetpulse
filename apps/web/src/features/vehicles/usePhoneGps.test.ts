import { act, cleanup, renderHook, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { setApiBaseUrl } from "../../services/apiClient";
import { phoneGpsService, type PhoneGpsStatus } from "../../services/phoneGpsService";
import { usePhoneGps } from "./usePhoneGps";

vi.mock("../../auth/useSession", () => ({ useSession: () => ({ accessToken: "jwt" }) }));
vi.mock("../../services/phoneGpsService");
const gps = vi.mocked(phoneGpsService);
const idle: PhoneGpsStatus = { state: "idle", linked: false, plate: null };
const linked: PhoneGpsStatus = { ...idle, linked: true, plate: "ABC" };
const collecting: PhoneGpsStatus = { ...linked, state: "collecting" };
const allowed = { location: "granted", notifications: "granted" } as const;

beforeEach(() => {
  vi.resetAllMocks();
  gps.isAvailable.mockReturnValue(true);
  gps.status.mockResolvedValue(idle);
  setApiBaseUrl("https://fleet.example/api");
});
afterEach(cleanup);

it("loads status and refreshes after link, start, stop and unlink", async () => {
  const { result } = renderHook(usePhoneGps);
  await waitFor(() => expect(result.current.status).toEqual(idle));

  gps.checkPermissions.mockResolvedValueOnce(allowed);
  gps.status.mockResolvedValue(linked);
  await act(() => result.current.link("1", "ABC"));
  expect(gps.link).toHaveBeenCalledWith("1", "ABC", "jwt", "https://fleet.example/api");
  // One touch is enough: the phone is linked and it already sends.
  expect(gps.start).toHaveBeenCalledOnce();
  expect(result.current.status).toEqual(linked);

  gps.checkPermissions.mockResolvedValue({ ...allowed, location: "prompt" });
  gps.requestPermissions.mockResolvedValue(allowed);
  gps.status.mockResolvedValue(collecting);
  await act(() => result.current.start());
  expect(gps.requestPermissions).toHaveBeenCalledOnce();
  expect(gps.start).toHaveBeenCalledTimes(2);
  expect(result.current.status).toEqual(collecting);

  gps.status.mockResolvedValue(linked);
  await act(() => result.current.stop());
  expect(gps.stop).toHaveBeenCalledOnce();
  expect(result.current.status).toEqual(linked);

  gps.status.mockResolvedValue(idle);
  await act(() => result.current.unlink());
  expect(gps.unlink).toHaveBeenCalledWith("jwt");
  expect(result.current.status).toEqual(idle);
});

it("shows an error when permission stays denied", async () => {
  gps.checkPermissions.mockResolvedValue({ ...allowed, notifications: "denied" });
  gps.requestPermissions.mockResolvedValue({ ...allowed, notifications: "denied" });
  const { result } = renderHook(usePhoneGps);
  await act(() => result.current.start());
  expect(gps.start).not.toHaveBeenCalled();
  expect(result.current.error).toBe("PERMISSIONS");
  expect(result.current.busy).toBe(false);
});

it("refreshes when the page becomes visible", async () => {
  const { result } = renderHook(usePhoneGps);
  await waitFor(() => expect(result.current.status).toEqual(idle));
  gps.status.mockResolvedValue(collecting);
  document.dispatchEvent(new Event("visibilitychange"));
  await waitFor(() => expect(result.current.status).toEqual(collecting));
});

it("skips all native calls outside the Android app", async () => {
  gps.isAvailable.mockReturnValue(false);
  const { result } = renderHook(usePhoneGps);
  expect(result.current.available).toBe(false);
  document.dispatchEvent(new Event("visibilitychange"));
  await result.current.link("1", "ABC");
  await result.current.unlink();
  await result.current.start();
  await result.current.stop();
  for (const [name, method] of Object.entries(gps)) {
    if (name !== "isAvailable") expect(method).not.toHaveBeenCalled();
  }
});

it("reads the battery setting after the driver answers (FTW-359)", async () => {
  gps.status.mockResolvedValue({ ...collecting, needsBattery: true });
  const { result } = renderHook(usePhoneGps);
  await waitFor(() => expect(result.current.status?.needsBattery).toBe(true));

  const focus = vi.spyOn(document, "hasFocus").mockReturnValue(false);
  let done = false;
  let asked!: Promise<void>;
  act(() => { asked = result.current.askBattery().then(() => { done = true; }); });
  await waitFor(() => expect(gps.askBattery).toHaveBeenCalledOnce());
  await new Promise((resolve) => setTimeout(resolve, 700));
  expect(done).toBe(false);

  gps.status.mockResolvedValue({ ...collecting, needsBattery: false });
  focus.mockReturnValue(true);
  await act(() => asked);
  expect(result.current.status?.needsBattery).toBe(false);
  focus.mockRestore();
});
