import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Me } from "../../model/user";
import type { Vehicle } from "../../model/vehicle";
import { LanguageProvider } from "../shared/language";
import type { VehicleRow } from "./vehicleRow";
import { VehiclesScreen } from "./VehiclesScreen";

const admin: Me = { userId: "u1", accountId: "a1", name: "Ana", role: "ACCOUNT_ADMIN", plan: "FLEET", accountStatus: "ACTIVE", canShareLinks: true };
const owner: Me = { ...admin, role: "VEHICLE_OWNER" };
const vehicles: Vehicle[] = [
  { id: "v1", plate: "PBA-1234", model: "Toyota Hilux", type: "PICKUP", device: { type: "GT06", imei: null } },
  { id: "v2", plate: "GYE-5521", model: "Hino 500", type: "TRUCK", device: { type: "PHONE", imei: null } },
];
const rows: VehicleRow[] = [
  { id: "v1", plate: "PBA-1234", model: "Toyota Hilux", type: "PICKUP", deviceType: "GT06", status: "parked", speed: "0 km/h", lastPosition: "", position: null, ignition: null, battery: "—" },
  { id: "v2", plate: "GYE-5521", model: "Hino 500", type: "TRUCK", deviceType: "PHONE", status: "parked", speed: "0 km/h", lastPosition: "", position: null, ignition: null, battery: "—" },
];

function renderScreen(me = admin, data = vehicles, rowData = rows) {
  const onNavigate = vi.fn();
  render(
    <QueryClientProvider client={new QueryClient()}>
      <LanguageProvider>
        <VehiclesScreen
          title="Vehicles"
          accessToken="t"
          me={me}
          vehicles={{ data, rows: rowData, state: "ready", retry: vi.fn(), signIn: vi.fn() } as never}
          filter="ACTIVE"
          onFilter={vi.fn()}
          onSignIn={vi.fn()}
          onNavigate={onNavigate}
        />
      </LanguageProvider>
    </QueryClientProvider>,
  );
  return { onNavigate };
}

describe("VehiclesScreen", () => {
  afterEach(cleanup);

  it("searches and says when nothing is found", () => {
    renderScreen();
    fireEvent.change(screen.getByRole("searchbox", { name: "Search by plate or model" }), { target: { value: "Hino" } });
    expect(screen.getByText("GYE-5521")).toBeTruthy();
    expect(screen.queryByText("PBA-1234")).toBeNull();
    fireEvent.change(screen.getByRole("searchbox", { name: "Search by plate or model" }), { target: { value: "missing" } });
    expect(screen.getByRole("status").textContent).toBe("Nothing found.");
  });

  it("navigates from See on the map", () => {
    const { onNavigate } = renderScreen();
    const row = screen.getAllByRole("listitem").find((item) => item.textContent?.includes("PBA-1234"))!;
    fireEvent.click(within(row).getByRole("button", { name: "More actions for PBA-1234" }));
    fireEvent.click(within(row).getByRole("button", { name: "See on the map", hidden: true }));
    expect(onNavigate).toHaveBeenCalledWith("map", "v1");
  });

  it("opens the archive question", () => {
    renderScreen();
    const row = screen.getAllByRole("listitem").find((item) => item.textContent?.includes("PBA-1234"))!;
    fireEvent.click(within(row).getByRole("button", { name: "More actions for PBA-1234" }));
    fireEvent.click(within(row).getByRole("button", { name: "Archive", hidden: true }));
    expect(screen.getByRole("dialog", { name: "Archive vehicle" }).textContent).toContain("PBA-1234");
  });

  it("has no menu or Add button for an owner", () => {
    renderScreen(owner);
    expect(screen.queryByRole("button", { name: "Add vehicle" })).toBeNull();
    expect(screen.queryByRole("button", { name: /More actions/ })).toBeNull();
  });

  it("has no search for one vehicle", () => {
    renderScreen(admin, [vehicles[0]!], [rows[0]!]);
    expect(screen.queryByRole("searchbox")).toBeNull();
  });
});
