import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { ShareLink } from "../../model/vehicle";
import { createShareLink, fetchShareLinks, revokeShareLink } from "../../services/shareLinkService";
import type { VehicleRow } from "./vehicleRow";
import { MyVehiclePage, type MyVehiclePageProps } from "./MyVehiclePage";

// jsdom cannot draw Leaflet: the map is tested in LiveMapView.test.tsx.
vi.mock("../map/LiveMapView", () => ({
  LiveMapView: ({ selectedId }: { selectedId: string }) => <p>{`map follows ${selectedId}`}</p>,
}));

vi.mock("./usePhoneGps", () => ({ usePhoneGps: () => ({ available: false }) }));
vi.mock("../../services/addressService", () => ({ fetchAddress: vi.fn(() => new Promise(() => {})) }));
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
  fetchTripLines: vi.fn(() => new Promise(() => undefined)),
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
  kmh: 62,
  driver: "Luis Mena",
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
        canShare={{ customer: false, personal: true }}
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
    expect(screen.getByText("Hino 500")).toBeTruthy();
    expect(screen.getByText("Luis Mena")).toBeTruthy();
    expect(screen.getByText("62")).toBeTruthy();
    expect(screen.getByText("On")).toBeTruthy();
    expect(screen.getByText(/12\/17\/26, 10:05 AM/)).toBeTruthy();
    expect(screen.getByText("map follows v1")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "SOS" }));
    expect(screen.getByRole("dialog", { name: "SOS" })).toBeTruthy();
  });

  it("shows only what the driver needs while it moves, and all again when it stops (FTW-377)", () => {
    const ago = (minutes: number) => new Date(Date.now() - minutes * 60_000).toISOString();
    for (const movement of [{ moving: true, since: ago(30) }, { moving: false, since: ago(1) }]) {
      renderPage({ rows: [{ ...row, movement }] });
      expect(screen.getByRole("region", { name: "Driving" })).toBeTruthy();
      expect(screen.getByRole("button", { name: "SOS" })).toBeTruthy();
      expect(screen.queryByText("Hino 500")).toBeNull();
      cleanup();
    }
    renderPage({ rows: [{ ...row, movement: { moving: false, since: ago(3) } }] });
    expect(screen.queryByRole("region", { name: "Driving" })).toBeNull();
    expect(screen.getByText("Hino 500")).toBeTruthy();
  });

  it("says No vehicle assigned when the driver has no vehicle, and refreshes", () => {
    const onRetry = vi.fn();
    renderPage({ state: "empty", rows: [], onRetry });
    expect(screen.getByRole("heading", { name: "No vehicle assigned" })).toBeTruthy();
    expect(screen.queryByText(/map follows/)).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Refresh" }));
    expect(onRetry).toHaveBeenCalledOnce();
  });

  it("says Stopped with a phone, and not the engine, which a phone does not know", () => {
    const since = new Date(Date.now() - 10 * 60_000).toISOString();
    renderPage({ rows: [{ ...row, deviceType: "PHONE", ignition: null, movement: { moving: false, since } }] });
    expect(screen.getByText("Stopped")).toBeTruthy();
    expect(screen.queryByText("Engine")).toBeNull();
  });

  it("shows the battery of the vehicle", () => {
    renderPage();
    expect(screen.getByText("87%")).toBeTruthy();
  });

  it("lets the driver create a link, see its QR code and cancel it", async () => {
    const link: ShareLink = {
      id: "l1",
      token: "tok",
      kind: "VEHICLE",
      url: "https://fleetpulse.app/t/tok",
      expiresAt: "2026-12-26T10:00:00.000Z",
      revoked: false,
      customerId: null,
      arrivalPlace: null,
      createdByName: "Driver A",
      mine: true,
    };
    vi.mocked(fetchShareLinks).mockResolvedValue([]);
    vi.mocked(createShareLink).mockResolvedValue(link);
    vi.mocked(revokeShareLink).mockResolvedValue(undefined);
    renderPage();
    fireEvent.click(screen.getByRole("button", { name: "Share" }));

    const dialog = screen.getByRole("dialog", { name: "Share PBA-1234" });
    expect(dialog.closest(".fp-driver-trip")).toBeNull();
    const create = screen.getByRole<HTMLButtonElement>("button", { name: "Create link" });
    await waitFor(() => expect(create.disabled).toBe(false));
    fireEvent.click(create);
    expect(await screen.findByRole("img", { name: "QR code of the link to PBA-1234" })).toBeTruthy();
    expect(createShareLink).toHaveBeenCalledWith("t", "v1", expect.anything());

    fireEvent.click(await screen.findByRole("button", { name: "Remove link" }));
    await waitFor(() => expect(screen.queryByRole("img", { name: /QR code/ })).toBeNull());
    expect(revokeShareLink).toHaveBeenCalledWith("t", "v1", "l1");

    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(screen.queryByRole("dialog")).toBeNull();
  });

  it("has no Share button when the driver cannot share links", () => {
    renderPage({ canShare: { customer: false, personal: false } });
    expect(screen.queryByRole("button", { name: "Share" })).toBeNull();
  });
});
