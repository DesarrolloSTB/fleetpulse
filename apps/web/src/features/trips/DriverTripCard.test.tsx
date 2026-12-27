import { active, arrived, planned, route, second } from "./tripFixtures";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, describe, expect, it, vi } from "vitest";
import { ApiError } from "../../services/apiClient";
import type { Trip } from "../../model/trips";
import { arriveTrip, fetchTrips, startTrip } from "../../services/tripService";
import { DriverTripCard } from "./DriverTripCard";
import { LanguageProvider } from "../shared/language";

vi.mock("../../services/tripService", () => ({
  fetchTrips: vi.fn(),
  startTrip: vi.fn(),
  arriveTrip: vi.fn(),
}));

const listMock = vi.mocked(fetchTrips);
const startMock = vi.mocked(startTrip);
const arriveMock = vi.mocked(arriveTrip);

function renderCard(trips: Trip[], position: [number, number] = [-0.18, -78.47], canAddTrips = false) {
  listMock.mockResolvedValue(trips);
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <LanguageProvider>
        <DriverTripCard accessToken="t" vehicleId="v1" plate="PBA-1234" position={position} canAddTrips={canAddTrips} />
      </LanguageProvider>
    </QueryClientProvider>,
  );
}

describe("DriverTripCard", () => {
  afterEach(() => {
    cleanup();
    localStorage.clear();
    vi.restoreAllMocks();
    vi.resetAllMocks();
  });

  it("shows a planned trip and starts it after one inline confirmation", async () => {
    const confirm = vi.spyOn(window, "confirm").mockReturnValue(true);
    startMock.mockResolvedValue({ ...active, id: planned.id });
    renderCard([planned]);

    expect(await screen.findByText("Ana Torres")).toBeTruthy();
    expect(screen.getByText("Quito")).toBeTruthy();
    expect(screen.getByText("Guayaquil")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Start trip" }));

    expect(screen.getByText("Start the trip to Guayaquil?")).toBeTruthy();
    expect(startMock).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    expect(screen.queryByRole("button", { name: "Confirm" })).toBeNull();

    fireEvent.click(screen.getByRole("button", { name: "Start trip" }));
    fireEvent.click(screen.getByRole("button", { name: "Confirm" }));
    await waitFor(() => expect(startMock).toHaveBeenCalledWith("t", "t1"));

    expect(await screen.findByRole("button", { name: "I have arrived" })).toBeTruthy();
    expect(confirm).not.toHaveBeenCalled();
    confirm.mockRestore();
  });

  it("offers a new trip only when the admin allows it", async () => {
    renderCard([planned]);
    await screen.findByText("Ana Torres");
    expect(screen.queryByRole("button", { name: "Add trip" })).toBeNull();
    cleanup();
    renderCard([], undefined, true);
    fireEvent.click(await screen.findByRole("button", { name: "Add trip" }));
    expect(screen.getByRole("dialog", { name: "New trip" })).toBeTruthy();
  });

  it("reports arrival from an active trip after confirmation", async () => {
    arriveMock.mockResolvedValue({ ...arrived, id: active.id });
    renderCard([active], [-2.17, -79.92]);

    fireEvent.click(await screen.findByRole("button", { name: "I have arrived" }));
    expect(screen.queryByText(/from the destination/)).toBeNull();
    expect(screen.getByText("Mark this trip as arrived?")).toBeTruthy();
    expect(document.activeElement).toBe(screen.getByRole("button", { name: "Confirm" }));
    fireEvent.click(screen.getByRole("button", { name: "Confirm" }));

    await waitFor(() => expect(arriveMock).toHaveBeenCalledWith("t", "t2", "leg1"));
    expect(await screen.findByText("No trip planned.")).toBeTruthy();
  });

  it("warns when the vehicle is more than 200 m away and lets the driver continue", async () => {
    const far: Trip = { ...active, routes: [{ ...active.routes[0]!, destination: { name: "Drop", lat: 0, lon: 0.01 } }] };
    arriveMock.mockResolvedValue({ ...far, status: "ARRIVED", arrivedAt: "2026-12-20T12:00:00Z" });
    renderCard([far], [0, 0]);

    fireEvent.click(await screen.findByRole("button", { name: "I have arrived" }));
    expect(screen.getByText("The vehicle is about 1.1 km from the destination")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Confirm" }));

    await waitFor(() => expect(arriveMock).toHaveBeenCalledWith("t", "t2", "leg1"));
  });

  it("starts the next trip", async () => {
    startMock.mockResolvedValue(active);
    renderCard([{ ...active, routes: [{ ...route, status: "ARRIVED" }, second] }]);
    expect(await screen.findByText("It starts alone when you leave Quito.")).toBeTruthy();
    expect(screen.getByText("Without customer")).toBeTruthy();
    expect(screen.queryByText(/^Next:/)).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Start trip" }));
    fireEvent.click(screen.getByRole("button", { name: "Confirm" }));
    await waitFor(() => expect(startMock).toHaveBeenCalledWith("t", "t2"));
  });

  it("loads the trip again when the vehicle was already on the next one", async () => {
    arriveMock.mockRejectedValue(new ApiError(409, "INVALID_TRIP_STATUS"));
    renderCard([{ ...active, routes: [route, second].map((leg, index) => ({ ...leg, status: index ? "PLANNED" : "ACTIVE" })) }]);
    expect(await screen.findByText("Next: Quito → Guayaquil")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "I have arrived" }));
    vi.mocked(fetchTrips).mockResolvedValue([{ ...active, routes: [{ ...route, status: "ARRIVED" }, { ...second, status: "ACTIVE" }] }]);
    fireEvent.click(screen.getByRole("button", { name: "Confirm" }));
    await waitFor(() => expect(screen.queryByText(/^Next:/)).toBeNull());
    expect(screen.getByRole("button", { name: "I have arrived" })).toBeTruthy();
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

    fireEvent.click(await screen.findByRole("button", { name: "Start trip" }));
    fireEvent.click(screen.getByRole("button", { name: "Confirm" }));
    expect((await screen.findByRole("alert")).textContent).toBe(message);
  });

  it("speaks Spanish (FTW-315)", async () => {
    localStorage.setItem("fleetpulse-language", "es");
    startMock.mockRejectedValue(new ApiError(409, "INVALID_TRIP_STATUS"));
    renderCard([planned]);
    fireEvent.click(await screen.findByRole("button", { name: "Iniciar viaje" }));
    expect(screen.getByText("¿Iniciar el viaje a Guayaquil?")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Confirmar" }));
    expect((await screen.findByRole("alert")).textContent).toBe("El estado del viaje cambió. Actualiza e intenta de nuevo.");
  });
});
