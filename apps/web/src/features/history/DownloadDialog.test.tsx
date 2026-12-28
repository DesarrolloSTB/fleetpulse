import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import type { Me } from "../../model/user";
import type { Vehicle } from "../../model/vehicle";
import { fetchAddress } from "../../services/addressService";
import { fetchAlertsBetween } from "../../services/alertService";
import { ApiError } from "../../services/apiClient";
import { saveFile } from "../../services/saveFile";
import { fetchStats } from "../../services/statsService";
import { fetchTripsBetween } from "../../services/tripService";
import { planned, route } from "../trips/tripFixtures";
import { DownloadDialog } from "./DownloadDialog";
import { historyFile } from "./historyFile";

vi.mock("../../services/addressService");
vi.mock("../../services/alertService");
vi.mock("../../services/saveFile");
vi.mock("../../services/statsService");
vi.mock("../../services/tripService");
vi.mock("./historyFile");
const vehicles = [{ id: "v1", plate: "PBA-1234", driverName: "Luis" }, { id: "v2", plate: "PBB-5678" }] as Vehicle[];
const alert = { id: "a", vehicleId: "v1", type: "OVER_SPEED", startedAt: "2026-12-20T12:00:00Z", lat: -0.2, lon: -78.5 } as const;
const started = { ...route, startedAt: "2026-12-20T12:00:00Z", origin: { lat: -0.20001, lon: -78.50001 } };
const trip = { ...planned, routes: [started, route] };
const onClose = vi.fn();

function open(min: string, hasTrips = true) {
  return render(
    <QueryClientProvider client={new QueryClient()}>
      <DownloadDialog token="t" vehicles={vehicles} me={{ plan: hasTrips ? "FLEET" : "PERSONAL", name: "Ana", accountName: "Andinos" } as Me} min={min} max="2026-12-25" onClose={onClose} />
    </QueryClientProvider>,
  );
}
const download = () => fireEvent.click(screen.getByRole("button", { name: "Download" }));

beforeEach(() => {
  vi.mocked(fetchAlertsBetween).mockResolvedValue([alert, { ...alert, vehicleId: "archived" }]);
  vi.mocked(fetchTripsBetween).mockResolvedValue([trip, { ...trip, vehicleId: "archived" }]);
  vi.mocked(fetchStats).mockResolvedValue([]);
  vi.mocked(fetchAddress).mockResolvedValue({ street: "Av. Amazonas" });
  vi.mocked(saveFile).mockResolvedValue(true);
});
afterEach(() => { cleanup(); vi.useRealTimers(); vi.clearAllMocks(); });

it("downloads the last 30 days of every vehicle of the list", async () => {
  open("2026-11-26");
  fireEvent.click(screen.getByRole("button", { name: "Last 30 days" }));
  download();
  await waitFor(() => expect(onClose).toHaveBeenCalled());
  expect(fetchAlertsBetween).toHaveBeenCalledWith("t", "2026-11-26", "2026-12-25");
  expect(historyFile).toHaveBeenCalledWith({
    company: "Andinos", user: "Ana", from: "2026-11-26", to: "2026-12-25", hasTrips: true, language: "en",
    vehicles: [
      // The trip that did not start is not in the file.
      { plate: "PBA-1234", driver: "Luis", stats: [], trips: [started], alerts: [alert] },
      { plate: "PBB-5678", driver: undefined, stats: [], trips: [], alerts: [] },
    ],
    streets: new Map([["-0.2000,-78.5000", "Av. Amazonas"]]),
  });
  // The place without a name and the alert are the same place.
  expect(fetchAddress).toHaveBeenCalledOnce();
  expect(vi.mocked(saveFile).mock.calls[0]![1]).toBe("fleetpulse-2026-11-26-to-2026-12-25.xlsx");
});

it("limits Personal to 7 days and asks for one vehicle without trips", async () => {
  open("2026-12-19", false);
  expect(screen.queryByText("Last 30 days")).toBeNull();
  fireEvent.click(screen.getByRole("button", { name: "Choose dates" }));
  const from = screen.getByLabelText<HTMLInputElement>("From");
  expect([from.min, from.max]).toEqual(["2026-12-19", "2026-12-25"]);
  fireEvent.change(from, { target: { value: "2026-12-24" } });
  fireEvent.change(screen.getByLabelText("Vehicle"), { target: { value: "v2" } });
  download();
  await waitFor(() => expect(onClose).toHaveBeenCalled());
  expect(vi.mocked(fetchStats).mock.calls).toEqual([["t", "v2", "2026-12-24", "2026-12-25"]]);
  expect(fetchTripsBetween).not.toHaveBeenCalled();
  expect(historyFile).toHaveBeenCalledWith(expect.objectContaining({ hasTrips: false, vehicles: [{ plate: "PBB-5678", driver: undefined, stats: [], trips: [], alerts: [] }] }));
});

it("shows the limit of the plan and stays open when the user does not choose where to save", async () => {
  vi.mocked(fetchAlertsBetween).mockRejectedValueOnce(new ApiError(403, "HISTORY_OUTSIDE_PLAN"));
  vi.mocked(saveFile).mockResolvedValue(false);
  open("2026-11-26");
  download();
  expect((await screen.findByRole("alert")).textContent).toBe("Your plan does not include these dates.");
  download();
  await waitFor(() => expect(saveFile).toHaveBeenCalled());
  expect(onClose).not.toHaveBeenCalled();
});

it("waits when the gateway asks to slow down", async () => {
  vi.useFakeTimers();
  vi.mocked(fetchStats).mockRejectedValueOnce(new ApiError(429));
  open("2026-11-26");
  download();
  await act(() => vi.advanceTimersByTimeAsync(10_000));
  expect(fetchStats).toHaveBeenCalledTimes(3);
  expect(saveFile).toHaveBeenCalled();
});

it("leaves out the numbers of a day with only alerts, and a street without an answer", async () => {
  const day = { date: "2026-12-20", distanceKm: 0, movingMinutes: 0, maxSpeedKmh: 0, alertCount: 1 };
  vi.mocked(fetchStats).mockResolvedValue([{ ...day, hasPositions: false }]);
  vi.mocked(fetchAddress).mockRejectedValue(new Error("down"));
  open("2026-11-26");
  download();
  await waitFor(() => expect(onClose).toHaveBeenCalled());
  const { vehicles: [first], streets } = vi.mocked(historyFile).mock.calls[0]![0];
  expect([first!.stats, streets.get("-0.2000,-78.5000")]).toEqual([[], ""]);
});

it("asks for no more streets after Cancel", async () => {
  let answer = (_address: object) => {};
  vi.mocked(fetchAlertsBetween).mockResolvedValue([alert, { ...alert, lat: -1 }]);
  vi.mocked(fetchAddress).mockReturnValueOnce(new Promise((resolve) => { answer = resolve; }));
  const { unmount } = open("2026-11-26");
  download();
  expect((await screen.findByRole("status")).textContent).toBe("Finding the streets: 1 of 2");
  unmount();
  await act(async () => answer({}));
  expect(fetchAddress).toHaveBeenCalledOnce();
  expect(historyFile).not.toHaveBeenCalled();
});

it("saves nothing when the user cancels before the file is ready", async () => {
  let ready = (_file: Blob) => {};
  vi.mocked(historyFile).mockReturnValueOnce(new Promise((resolve) => { ready = resolve; }));
  const { unmount } = open("2026-11-26");
  download();
  await waitFor(() => expect(historyFile).toHaveBeenCalled());
  unmount();
  await act(async () => ready(new Blob()));
  expect(saveFile).not.toHaveBeenCalled();
});
