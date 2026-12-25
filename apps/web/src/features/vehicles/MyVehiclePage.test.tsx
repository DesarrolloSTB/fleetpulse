import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, describe, expect, it, vi } from "vitest";
import { fetchShareLinks } from "../../services/shareLinkService";
import type { VehicleRow } from "./vehicleRow";
import { MyVehiclePage, type MyVehiclePageProps } from "./MyVehiclePage";

// jsdom cannot draw Leaflet: the map is tested in LiveMapView.test.tsx.
vi.mock("../map/LiveMapView", () => ({
  LiveMapView: ({ selectedId }: { selectedId: string }) => <p>{`map follows ${selectedId}`}</p>,
}));

vi.mock("./usePhoneGps", () => ({ usePhoneGps: () => ({ available: false }) }));
vi.mock("../../auth/useSession", () => ({
  useSession: () => ({
    status: "signedIn",
    userName: "Luis Mena",
    accessToken: "t",
    error: null,
    signIn: vi.fn(),
    signOut: vi.fn(),
  }),
}));
vi.mock("../../services/tripService", () => ({
  fetchTrips: vi.fn(() => new Promise(() => undefined)),
  startTrip: vi.fn(),
  arriveTrip: vi.fn(),
}));
vi.mock("../../services/shareLinkService", () => ({
  fetchShareLinks: vi.fn(),
  createShareLink: vi.fn(),
  revokeShareLink: vi.fn(),
}));

const row: VehicleRow = {
  id: "v1",
  plate: "PBA-1234",
  model: "Hino 500",
  type: "PICKUP",
  deviceType: "GT06",
  status: "online",
  speed: "62 km/h",
  lastPosition: "12/17/26, 10:05 AM",
  position: [-0.18, -78.47],
  ignition: true,
  battery: "87%",
};

function renderPage(props: Partial<MyVehiclePageProps> = {}) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MyVehiclePage
        state="ready"
        rows={[row]}
        connected
        driverName="Luis Mena"
        canShareLinks
        onRetry={vi.fn()}
        onSignIn={vi.fn()}
        {...props}
      />
    </QueryClientProvider>,
  );
}

describe("MyVehiclePage", () => {
  afterEach(cleanup);

  it("shows the assigned vehicle and the map follows it", () => {
    renderPage();
    expect(screen.getByRole("heading", { name: "PBA-1234" })).toBeTruthy();
    expect(screen.getByText("Hino 500 · Luis Mena")).toBeTruthy();
    expect(screen.getByText("62 km/h")).toBeTruthy();
    expect(screen.getByText("On")).toBeTruthy();
    expect(screen.getByText("12/17/26, 10:05 AM")).toBeTruthy();
    expect(screen.getByText("map follows v1")).toBeTruthy();
    // SOS keeps its place but does nothing until FTW-187.
    expect((screen.getByRole("button", { name: "SOS" }) as HTMLButtonElement).disabled).toBe(true);
  });

  it("says No vehicle assigned when the driver has no vehicle, and refreshes", () => {
    const onRetry = vi.fn();
    renderPage({ state: "empty", rows: [], onRetry });
    expect(screen.getByRole("heading", { name: "No vehicle assigned" })).toBeTruthy();
    expect(screen.queryByText(/map follows/)).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Refresh" }));
    expect(onRetry).toHaveBeenCalledOnce();
  });

  it("shows the battery of the vehicle", () => {
    renderPage();
    expect(screen.getByText("87%")).toBeTruthy();
  });

  it("opens the share dialog outside the trip card", () => {
    vi.mocked(fetchShareLinks).mockResolvedValue([]);
    renderPage();
    fireEvent.click(screen.getByRole("button", { name: "Share" }));

    const dialog = screen.getByRole("dialog", { name: "Share PBA-1234" });
    expect(dialog.closest(".fp-driver-trip")).toBeNull();
  });

  it("has no Share button when the driver cannot share links", () => {
    renderPage({ canShareLinks: false });
    expect(screen.queryByRole("button", { name: "Share" })).toBeNull();
  });
});
