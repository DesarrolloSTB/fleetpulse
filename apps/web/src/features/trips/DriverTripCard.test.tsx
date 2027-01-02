import { active, arrived, planned, route, second } from "./tripFixtures";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, describe, expect, it, vi } from "vitest";
import { ApiError } from "../../services/apiClient";
import type { Trip } from "../../model/trips";
import { arriveTrip, fetchTrips, startTrip } from "../../services/tripService";
import { DriverTripCard } from "./DriverTripCard";
import { LanguageProvider } from "../shared/language";
import { slide } from "../shared/slideFixture";

vi.mock("../../services/tripService", () => ({
  fetchTrips: vi.fn(),
  startTrip: vi.fn(),
  arriveTrip: vi.fn(),
}));

const listMock = vi.mocked(fetchTrips);
const startMock = vi.mocked(startTrip);
const arriveMock = vi.mocked(arriveTrip);

const AT_THE_END: [number, number] = [-2.17, -79.92];

function renderCard(trips: Trip[], position: [number, number] | null = [-0.18, -78.47]) {
  listMock.mockResolvedValue(trips);
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <LanguageProvider>
        <DriverTripCard accessToken="t" vehicleId="v1" plate="PBA-1234" position={position} canShare={{ customer: false, personal: false }} />
      </LanguageProvider>
    </QueryClientProvider>,
  );
}

const press = async (name: string) => fireEvent.click((await screen.findAllByRole("button", { name })).at(-1)!);
const theSlide = () => screen.findByRole("button", { name: "Slide on arrival" });

describe("DriverTripCard", () => {
  afterEach(() => {
    cleanup();
    localStorage.clear();
    vi.resetAllMocks();
  });

  it("shows a planned trip and starts it after a question", async () => {
    startMock.mockResolvedValue({ ...active, id: planned.id });
    renderCard([planned]);
    expect(await screen.findByText("Ana Torres")).toBeTruthy();
    expect(document.body.textContent).toContain("Quito to Guayaquil");
    await press("Start trip");
    expect(screen.getByRole("dialog").textContent).toContain("Start the trip Quito - Guayaquil of PBA-1234?");
    await press("Cancel");
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(startMock).not.toHaveBeenCalled();

    await press("Start trip");
    listMock.mockResolvedValue([{ ...active, id: planned.id }]);
    await press("Start trip");
    await waitFor(() => expect(startMock).toHaveBeenCalledWith("t", "t1"));
    expect(await theSlide()).toBeTruthy();
  });

  it("marks the arrival with the slide alone at the destination, and says it", async () => {
    arriveMock.mockResolvedValue({ ...arrived, id: active.id });
    renderCard([active], AT_THE_END);
    await theSlide();
    slide("Slide on arrival", 0.5);
    expect(arriveMock).not.toHaveBeenCalled();
    listMock.mockResolvedValue([arrived]);
    slide("Slide on arrival", 1);
    await waitFor(() => expect(arriveMock).toHaveBeenCalledWith("t", "t2", "leg1"));
    expect((await screen.findByRole("status")).textContent).toBe("Arrived at Guayaquil");
    expect(screen.getByText("No trip planned.")).toBeTruthy();
  });

  it("asks when the vehicle is far, and to keep driving is the main answer (FTW-348)", async () => {
    const far: Trip = { ...active, routes: [{ ...active.routes[0]!, destination: { name: "Drop", lat: 0, lon: 0.01 } }] };
    arriveMock.mockResolvedValue({ ...far, status: "ARRIVED", arrivedAt: "2026-12-20T12:00:00Z" });
    renderCard([far], [0, 0]);
    await theSlide();
    slide("Slide on arrival", 1);
    expect(screen.getByRole("dialog").textContent).toContain("The vehicle is about 1.1 km from the destination, in a straight line.");
    expect(screen.getByRole("button", { name: "Keep driving" }).className).toContain("primary");
    await press("Keep driving");
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(arriveMock).not.toHaveBeenCalled();

    slide("Slide on arrival", 1);
    await press("Yes, it arrived");
    await waitFor(() => expect(arriveMock).toHaveBeenCalledWith("t", "t2", "leg1"));
  });

  it("asks when nobody knows where the vehicle is, and with a keyboard", async () => {
    renderCard([active], null);
    await theSlide();
    slide("Slide on arrival", 1);
    expect(screen.getByRole("dialog", { name: "Already in Guayaquil?" })).toBeTruthy();
    cleanup();
    renderCard([active], AT_THE_END);
    fireEvent.click(await theSlide(), { detail: 0 });
    expect(screen.getByRole("dialog", { name: "Already in Guayaquil?" })).toBeTruthy();
    expect(arriveMock).not.toHaveBeenCalled();
  });

  it("starts the next trip", async () => {
    startMock.mockResolvedValue(active);
    renderCard([{ ...active, routes: [{ ...route, status: "ARRIVED" }, second] }]);
    expect(await screen.findByText("It starts alone when you leave Quito.")).toBeTruthy();
    expect(screen.getByText("Without customer")).toBeTruthy();
    expect(screen.queryByText(/^Next:/)).toBeNull();
    await press("Start trip");
    await press("Start trip");
    await waitFor(() => expect(startMock).toHaveBeenCalledWith("t", "t2"));
  });

  it("loads the trip again when the vehicle was already on the next one", async () => {
    arriveMock.mockRejectedValue(new ApiError(409, "INVALID_TRIP_STATUS"));
    renderCard([active], AT_THE_END);
    await waitFor(() => expect(document.body.textContent).toContain("Next: Quito to Guayaquil"));
    listMock.mockResolvedValue([{ ...active, routes: [{ ...route, status: "ARRIVED" }, { ...second, status: "ACTIVE" }] }]);
    slide("Slide on arrival", 1);
    expect((await screen.findByRole("alert")).textContent).toBe("The trip status changed. Refresh and try again.");
    await waitFor(() => expect(screen.queryByText(/^Next:/)).toBeNull());
    expect(await theSlide()).toBeTruthy();
  });

  it("shows no trip for an already arrived trip", async () => {
    renderCard([arrived]);
    expect(await screen.findByText("No trip planned.")).toBeTruthy();
  });

  it.each([
    [new ApiError(409, "INVALID_TRIP_STATUS"), "The trip status changed. Refresh and try again."],
    [new ApiError(409, "VEHICLE_HAS_ACTIVE_TRIP"), "This vehicle already has an active trip."],
    [new ApiError(403, "ACCOUNT_READ_ONLY"), "Your account is read-only until the payment is made."],
  ])("shows the API message for %s", async (error, message) => {
    startMock.mockRejectedValue(error);
    renderCard([planned]);
    await press("Start trip");
    await press("Start trip");
    expect((await screen.findByRole("alert")).textContent).toBe(message);
  });

  it("speaks Spanish (FTW-315)", async () => {
    localStorage.setItem("fleetpulse-language", "es");
    renderCard([active], null);
    await screen.findByRole("button", { name: "Desliza al llegar" });
    slide("Desliza al llegar", 1);
    expect(screen.getByRole("dialog", { name: "¿Ya llegó a Guayaquil?" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Seguir en viaje" })).toBeTruthy();
  });
});
