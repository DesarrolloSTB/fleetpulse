import { act, cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Alert } from "../../model/alert";
import type { Me } from "../../model/user";
import type { Vehicle } from "../../model/vehicle";
import { fetchAlerts } from "../../services/alertService";
import { ApiError } from "../../services/apiClient";
import { attendSos } from "../../services/sosService";
import { fetchVehicles } from "../../services/vehicleService";
import type { LiveHandlers } from "../shared/useLiveTopics";
import { SosBand } from "./SosBand";
import { useSiren } from "./useSiren";
import { sentHere } from "./useSendSos";

vi.mock("../../services/alertService", () => ({ fetchAlerts: vi.fn() }));
vi.mock("../../services/vehicleService", () => ({ fetchVehicles: vi.fn() }));
vi.mock("../../services/sosService", () => ({ attendSos: vi.fn() }));
vi.mock("./useSiren", () => ({ useSiren: vi.fn() }));
const live = vi.hoisted(() => ({ topics: [] as string[], handlers: {} as LiveHandlers<unknown> }));
vi.mock("../shared/useLiveTopics", () => ({
  useLiveTopics: (_: string, topics: string[], handlers: LiveHandlers<unknown>) => Object.assign(live, { topics, handlers }),
}));

const admin = { userId: "u1", accountId: "acc", name: "Ana", role: "ACCOUNT_ADMIN", plan: "FLEET", accountStatus: "ACTIVE" } as Me;
const owner = { ...admin, role: "VEHICLE_OWNER" } as Me;
const truck = { id: "v1", plate: "ABC-1234", model: "Hino", type: "TRUCK", device: { type: "GT06" }, driverName: "Carlos M.", driverPhone: "099 000 0000" } as Vehicle;
const alone = { ...truck, id: "v2", plate: "PCD-5678", driverName: null, driverPhone: null } as Vehicle;
const sos = (over: Partial<Alert> = {}) => ({ id: "a1", vehicleId: "v1", type: "SOS", startedAt: new Date().toISOString(), ...over }) as Alert;

const band = () => screen.queryByRole("region", { name: "Emergency" });
const loud = () => vi.mocked(useSiren).mock.lastCall?.[0];

/** The server saves an SOS before it sends the live message. */
function arrive(message: Alert, open: Alert[]) {
  vi.mocked(fetchAlerts).mockResolvedValue(open);
  act(() => live.handlers.onMessage(message));
}

async function show(me: Me, open: Alert[]) {
  vi.mocked(fetchAlerts).mockResolvedValue(open);
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <SosBand accessToken="t" me={me} />
    </QueryClientProvider>,
  );
  if (open.some((alert) => alert.type === "SOS")) await screen.findByText(/ABC-1234|PCD-5678/);
  else await waitFor(() => expect(fetchVehicles).toHaveBeenCalled());
}

describe("SosBand", () => {
  beforeEach(() => vi.mocked(fetchVehicles).mockResolvedValue([truck, alone]));
  afterEach(() => {
    cleanup();
    sentHere.clear();
    vi.clearAllMocks();
  });

  it("shows the open SOS with the driver and the two calls", async () => {
    await show(admin, [sos(), { ...sos({ id: "a2" }), type: "LOW_BATTERY" }]);
    expect(screen.getByRole("alert").textContent).toBe("Emergency SOS ABC-1234 · Carlos M.");
    // Outside of the alert: a screen reader must not read it again each minute.
    expect(screen.getByText("· now").closest("[role=alert]")).toBeNull();
    expect(screen.getByRole("link", { name: /Call driver/ }).getAttribute("href")).toBe("tel:0990000000");
    expect(screen.getByRole("link", { name: "Call 911" }).getAttribute("href")).toBe("tel:911");
    expect(loud()).toBe(true);
  });

  it("says that the SOS comes from the button of the vehicle (FTW-278)", async () => {
    await show(admin, [sos({ value: "Panic button of the vehicle" })]);
    expect(screen.getByRole("alert").textContent).toBe("Emergency SOS ABC-1234 · Carlos M. · Panic button of the vehicle");
  });

  it("shows nothing without an open SOS", async () => {
    await show(admin, [{ ...sos(), type: "OVER_SPEED" }]);
    expect(band()).toBeNull();
    expect(loud()).toBe(false);
  });

  it("says that there is no phone when the vehicle has no driver", async () => {
    await show(admin, [sos({ vehicleId: "v2" })]);
    expect(screen.getByText("No phone saved")).toBeTruthy();
    expect(screen.queryByRole("link", { name: /Call driver/ })).toBeNull();
  });

  it("opens with a live message and goes away when another admin attends it", async () => {
    await show(admin, []);
    expect(live.topics).toEqual(["account.acc.alerts"]);
    await waitFor(() => expect(fetchAlerts).toHaveBeenCalled());
    arrive(sos(), [sos()]);
    expect(await screen.findByText(/ABC-1234/)).toBeTruthy();
    arrive(sos({ closedAt: new Date().toISOString() }), []);
    await waitFor(() => expect(band()).toBeNull());
  });

  it("asks again after a live message, so an old answer cannot bring back an attended SOS", async () => {
    await show(admin, [sos()]);
    let answer = (_: Alert[]) => {};
    vi.mocked(fetchAlerts).mockReturnValueOnce(new Promise((resolve) => (answer = resolve)));
    act(() => live.handlers.onConnect());
    arrive(sos({ closedAt: new Date().toISOString() }), []);
    await act(async () => answer([sos()]));
    await waitFor(() => expect(band()).toBeNull());
  });

  it("lets an owner hear only the own vehicles, without attending the SOS", async () => {
    await show(owner, [sos()]);
    expect(live.topics).toEqual(["vehicle.v1.alerts", "vehicle.v2.alerts"]);
    expect(screen.queryByRole("button", { name: "Mark as attended" })).toBeNull();
  });

  it("mutes the sound until another SOS opens", async () => {
    await show(admin, [sos()]);
    fireEvent.click(screen.getByRole("button", { name: "Mute" }));
    expect(loud()).toBe(false);
    expect(screen.queryByRole("button", { name: "Mute" })).toBeNull();
    const second = sos({ id: "a3", vehicleId: "v2" });
    arrive(second, [second, sos()]);
    await screen.findByText(/PCD-5678/);
    expect(loud()).toBe(true);
  });

  it("never sounds on the phone of the person in danger, but a later SOS of the vehicle does", async () => {
    sentHere.set("v1", null);
    await show(owner, [sos()]);
    expect(loud()).toBe(false);
    cleanup();
    sentHere.set("v1", "a1");
    await show(owner, [sos()]);
    expect(loud()).toBe(false);
    cleanup();
    await show(owner, [sos({ id: "a9" })]);
    expect(loud()).toBe(true);
    cleanup();
    sentHere.clear();
    await show({ ...admin, plan: "PERSONAL" }, [sos()]);
    expect(loud()).toBe(false);
  });

  const attend = async (note: string) => {
    fireEvent.click(screen.getByRole("button", { name: "Mark as attended" }));
    fireEvent.change(screen.getByRole("textbox", { name: "What happened?" }), { target: { value: note } });
    vi.mocked(fetchAlerts).mockResolvedValue([]);
    fireEvent.submit(screen.getByRole("textbox").closest("form")!);
  };

  it("marks the SOS as attended with a note", async () => {
    vi.mocked(attendSos).mockResolvedValue(sos());
    await show(admin, [sos()]);
    await attend("The driver is fine");
    await waitFor(() => expect(band()).toBeNull());
    expect(attendSos).toHaveBeenCalledExactlyOnceWith("t", "a1", "The driver is fine");
  });

  it("accepts that another admin attended it before, and explains any other error", async () => {
    vi.mocked(attendSos).mockRejectedValueOnce(new ApiError(409));
    await show(admin, [sos()]);
    await attend("Late");
    await waitFor(() => expect(band()).toBeNull());
    cleanup();

    vi.mocked(attendSos).mockRejectedValueOnce(new ApiError(500));
    await show(admin, [sos()]);
    await attend("Try");
    expect(await screen.findByText("Could not save it. Try again.")).toBeTruthy();
    expect(band()).not.toBeNull();
  });
});
