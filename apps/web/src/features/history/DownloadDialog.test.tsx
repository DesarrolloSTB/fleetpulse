import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import type { Vehicle } from "../../model/vehicle";
import { fetchAlertsBetween } from "../../services/alertService";
import { ApiError } from "../../services/apiClient";
import { saveFile } from "../../services/saveFile";
import { fetchStats } from "../../services/statsService";
import { fetchTripsBetween } from "../../services/tripService";
import { planned } from "../trips/tripFixtures";
import { DownloadDialog } from "./DownloadDialog";
import { historyFile } from "./historyFile";

vi.mock("../../services/alertService");
vi.mock("../../services/saveFile");
vi.mock("../../services/statsService");
vi.mock("../../services/tripService");
vi.mock("./historyFile");
const vehicles = [{ id: "v1", plate: "PBA-1234" }, { id: "v2", plate: "PBB-5678" }] as Vehicle[];
const alert = { id: "a", vehicleId: "v1", type: "OVER_SPEED", startedAt: "2026-12-20T12:00:00Z" } as const;
const onClose = vi.fn();

function open(min: string, hasTrips = true) {
  return render(
    <QueryClientProvider client={new QueryClient()}>
      <DownloadDialog token="t" vehicles={vehicles} hasTrips={hasTrips} min={min} max="2026-12-25" onClose={onClose} />
    </QueryClientProvider>,
  );
}
const download = () => fireEvent.click(screen.getByRole("button", { name: "Download" }));

beforeEach(() => {
  vi.mocked(fetchAlertsBetween).mockResolvedValue([alert, { ...alert, vehicleId: "archived" }]);
  vi.mocked(fetchTripsBetween).mockResolvedValue([planned, { ...planned, vehicleId: "archived" }]);
  vi.mocked(fetchStats).mockResolvedValue([]);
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
    trips: [planned],
    days: [{ plate: "PBA-1234", stats: [] }, { plate: "PBB-5678", stats: [] }],
    alerts: [{ plate: "PBA-1234", alert }],
  });
  expect(vi.mocked(saveFile).mock.calls[0]![1]).toBe("fleetpulse-history-2026-11-26-to-2026-12-25.xlsx");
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
  expect(historyFile).toHaveBeenCalledWith({ trips: undefined, days: [{ plate: "PBB-5678", stats: [] }], alerts: [] });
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
