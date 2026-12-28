import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import type { ReactNode } from "react";
import type { Me } from "../../model/user";
import { afterEach, expect, it, vi } from "vitest";
import { fetchVehicles } from "../../services/vehicleService";
import { fetchHistory } from "../../services/historyService";
import { ApiError } from "../../services/apiClient";
import { LanguageProvider } from "../shared/language";
import { HistoryPage } from "./HistoryPage";

vi.mock("../../services/vehicleService");
vi.mock("../../services/historyService");
vi.mock("../../services/statsService", () => ({ fetchStats: () => Promise.resolve([]) }));
const map = vi.hoisted(() => ({ fitBounds: vi.fn() }));
vi.mock("react-leaflet", () => {
  const layer = ({ children }: { children?: ReactNode }) => <div>{children}</div>;
  return { CircleMarker: layer, Tooltip: layer, Polyline: layer, useMap: () => map };
});
vi.mock("../map/BaseMap", () => ({ BaseMap: ({ children }: { children?: ReactNode }) => <div>{children}</div> }));
const vehicle = { id: "v", plate: "ABC", model: "Van", type: "TRUCK", device: { type: "GT06" } } as const;
const points = [
  { recordedAt: "2026-12-01T05:00:00Z", lat: 1, lon: 2 },
  { recordedAt: "2026-12-01T10:00:00Z", lat: 3, lon: 4, speed: 40 },
];
function open(plan: "PERSONAL" | "FLEET" | "BUSINESS", initialDay?: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(<QueryClientProvider client={client}><LanguageProvider><HistoryPage token="t" me={{ plan } as Me} initial="v" initialDay={initialDay} /></LanguageProvider></QueryClientProvider>);
}
afterEach(() => { cleanup(); localStorage.clear(); vi.useRealTimers(); vi.restoreAllMocks(); vi.clearAllMocks(); });

it.each([["PERSONAL", "2026-11-25"], ["FLEET", "2026-11-02"], ["BUSINESS", "2026-09-03"]] as const)(
  "limits the picker to local dates for %s", async (plan, min) => {
    vi.useFakeTimers({ now: Date.parse("2026-12-02T04:59:00Z"), toFake: ["Date"] });
    vi.mocked(fetchVehicles).mockResolvedValue([]);
    open(plan);
    expect(await screen.findByText("No vehicles yet.")).toBeTruthy();
    const input = screen.getByLabelText("Day") as HTMLInputElement;
    expect([input.min, input.max]).toEqual([min, "2026-12-01"]);
    expect(fetchHistory).not.toHaveBeenCalled();
  },
);

it("opens the day of an alert, but does not wait for a day that the plan does not keep", async () => {
  vi.useFakeTimers({ now: Date.parse("2026-12-02T04:59:00Z"), toFake: ["Date"] });
  vi.mocked(fetchVehicles).mockResolvedValue([vehicle]);
  vi.mocked(fetchHistory).mockResolvedValue([]);
  open("PERSONAL", "2026-11-28");
  expect(await screen.findByText("No positions for this day.")).toBeTruthy();
  expect(fetchHistory).toHaveBeenCalledExactlyOnceWith("t", "v", "2026-11-28");
  cleanup();
  open("PERSONAL", "2026-11-01");
  expect(await screen.findByText("This data is no longer available.")).toBeTruthy();
  expect(fetchHistory).toHaveBeenCalledOnce();
  fireEvent.click(screen.getByRole("button", { name: "See today" }));
  expect(await screen.findByText("No positions for this day.")).toBeTruthy();
});

it("speaks Spanish, from the numbers of the day to the window of the file", async () => {
  localStorage.setItem("fleetpulse-language", "es");
  vi.mocked(fetchVehicles).mockResolvedValue([vehicle]);
  vi.mocked(fetchHistory).mockResolvedValue(points);
  open("FLEET");
  expect(await screen.findByText("Distancia")).toBeTruthy();
  expect(screen.getByText("0,0")).toBeTruthy();
  expect(await screen.findByRole("region", { name: "Mapa de la ruta" }, { timeout: 5000 })).toBeTruthy();
  expect(screen.getByRole("button", { name: "Reproducir" })).toBeTruthy();
  fireEvent.click(screen.getByRole("button", { name: "Descargar Excel" }));
  expect(screen.getByRole("button", { name: "7 días" })).toBeTruthy();
});

it("shows the loading state, and the error state with Try again", async () => {
  vi.mocked(fetchVehicles).mockRejectedValueOnce(new Error("network")).mockResolvedValue([]);
  open("FLEET");
  expect(screen.getByRole("status").textContent).toBe("Loading vehicles…");
  expect((await screen.findByRole("alert")).textContent).toContain("Could not load the route history.");
  fireEvent.click(screen.getByRole("button", { name: "Try again" }));
  expect(await screen.findByText("No vehicles yet.")).toBeTruthy();
});

it("retries expired history, skips a long stop at 16x and seeks through original points", async () => {
  vi.mocked(fetchVehicles).mockResolvedValue([{ ...vehicle, id: "other" }, vehicle]);
  vi.mocked(fetchHistory).mockRejectedValueOnce(new ApiError(403, "HISTORY_OUTSIDE_PLAN")).mockResolvedValueOnce(points).mockResolvedValue([]);
  open("FLEET");
  expect(await screen.findByText("This data is no longer available.")).toBeTruthy();
  expect(fetchHistory).toHaveBeenCalledWith("t", "v", expect.any(String));
  fireEvent.click(screen.getByText("Try again"));
  // The map is loaded with lazy(); under load its chunk can take more than the 1 s default (FTW-75 audit).
  const routeMap = within(await screen.findByRole("region", { name: "Route map" }, { timeout: 5000 }));
  expect(routeMap.getByText("Start")).toBeTruthy();
  expect(routeMap.getByText("End")).toBeTruthy();
  expect(screen.getByRole("region", { name: "Summary of the day" })).toBeTruthy();
  expect(map.fitBounds).toHaveBeenCalledWith([[1, 2], [3, 4]], expect.anything());
  vi.useFakeTimers();
  fireEvent.click(screen.getByRole("button", { name: "16x" }));
  fireEvent.click(screen.getByText("Play"));
  fireEvent.click(screen.getByText("Pause"));
  fireEvent.click(screen.getByText("Play"));
  act(() => vi.advanceTimersByTime(100));
  expect(screen.getByText(/40 km\/h/)).toBeTruthy();
  fireEvent.change(screen.getByRole("slider"), { target: { value: "0" } });
  expect(screen.getByText(/Speed unavailable/)).toBeTruthy();
  vi.useRealTimers();
  fireEvent.change(screen.getByLabelText("Vehicle"), { target: { value: "other" } });
  expect(await screen.findByText("No positions for this day.")).toBeTruthy();
});

it("opens the window of the Excel file", async () => {
  vi.mocked(fetchVehicles).mockResolvedValue([vehicle]);
  vi.mocked(fetchHistory).mockResolvedValue([]);
  open("FLEET");
  fireEvent.click(await screen.findByRole("button", { name: "Download Excel" }));
  expect(screen.getByRole("dialog", { name: "Download Excel" })).toBeTruthy();
  fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
  expect(screen.queryByRole("dialog")).toBeNull();
});
