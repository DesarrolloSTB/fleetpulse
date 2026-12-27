import { act, cleanup, render, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { phoneGpsService } from "../../services/phoneGpsService";
import { registerPhone } from "../../services/sosService";
import { SosPhone } from "./SosPhone";

vi.mock("../../services/sosService", () => ({ registerPhone: vi.fn() }));
vi.mock("../../services/phoneGpsService", () => ({
  phoneGpsService: { isAvailable: vi.fn(), startSos: vi.fn(), takeSos: vi.fn(), checkPermissions: vi.fn(), requestPermissions: vi.fn() },
}));
const gps = vi.mocked(phoneGpsService);
const onOpen = vi.fn();

const show = (covered = false) =>
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <SosPhone accessToken="t" covered={covered} onOpen={onOpen} />
    </QueryClientProvider>,
  );

describe("SosPhone", () => {
  beforeEach(() => {
    gps.isAvailable.mockReturnValue(true);
    gps.startSos.mockResolvedValue({ phoneId: "the-phone" });
    gps.takeSos.mockResolvedValue({});
    gps.checkPermissions.mockResolvedValue({ location: "prompt", notifications: "prompt" });
  });
  afterEach(() => {
    cleanup();
    vi.resetAllMocks();
  });

  it("asks for the notifications and gives the phone to the server", async () => {
    show();
    await waitFor(() => expect(registerPhone).toHaveBeenCalledWith("t", "the-phone"));
    expect(gps.requestPermissions).toHaveBeenCalledWith(["notifications"]);
  });

  it("does not ask again after an answer", async () => {
    gps.checkPermissions.mockResolvedValue({ location: "prompt", notifications: "denied" });
    show();
    await waitFor(() => expect(registerPhone).toHaveBeenCalled());
    expect(gps.requestPermissions).not.toHaveBeenCalled();
  });

  it("asks for nothing in an app without Firebase", async () => {
    gps.startSos.mockResolvedValue({});
    show();
    await waitFor(() => expect(gps.startSos).toHaveBeenCalled());
    expect(gps.checkPermissions).not.toHaveBeenCalled();
    expect(registerPhone).not.toHaveBeenCalled();
  });

  it("opens the vehicle of the notification that the person touched", async () => {
    gps.takeSos.mockResolvedValueOnce({ vehicleId: "v1" });
    // The opening of the app does not stop it, only the question of the permission.
    show(true);
    await waitFor(() => expect(onOpen).toHaveBeenCalledExactlyOnceWith("v1"));

    gps.takeSos.mockResolvedValueOnce({ vehicleId: "v2" });
    await act(async () => void document.dispatchEvent(new Event("visibilitychange")));
    expect(onOpen).toHaveBeenLastCalledWith("v2");
    expect(gps.startSos).not.toHaveBeenCalled();
  });

  it("does nothing in the browser", () => {
    gps.isAvailable.mockReturnValue(false);
    show();
    expect(gps.startSos).not.toHaveBeenCalled();
    expect(gps.takeSos).not.toHaveBeenCalled();
  });
});
