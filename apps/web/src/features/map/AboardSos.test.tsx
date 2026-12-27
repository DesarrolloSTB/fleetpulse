import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { PhoneGpsStatus } from "../../services/phoneGpsService";
import { usePhoneGps } from "../vehicles/usePhoneGps";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { AboardSos } from "./AboardSos";

vi.mock("../vehicles/usePhoneGps", () => ({ usePhoneGps: vi.fn() }));
vi.mock("../sos/SosButton", () => ({ SosButton: ({ vehicle }: { vehicle: VehicleRow }) => <button>{`SOS ${vehicle.plate}`}</button> }));

const rows = [{ id: "1", plate: "PBA-1234" }, { id: "2", plate: "PBB-5678" }] as VehicleRow[];

function renderWith(status: PhoneGpsStatus | null) {
  vi.mocked(usePhoneGps).mockReturnValue({ status } as ReturnType<typeof usePhoneGps>);
  render(<AboardSos rows={rows} accessToken="t" />);
}

describe("AboardSos", () => {
  afterEach(cleanup);

  it("has the SOS of the vehicle that this phone follows", () => {
    renderWith({ state: "collecting", linked: true, plate: "PBB-5678" });
    expect(screen.getByRole("button").textContent).toBe("SOS PBB-5678");
  });

  it.each([
    ["the phone stopped", { state: "idle", linked: true, plate: "PBB-5678" }],
    ["the vehicle is of another person", { state: "collecting", linked: true, plate: "ZZZ-0001" }],
    ["there is no answer yet", null],
  ] as const)("is not there when %s", (_, status) => {
    renderWith(status);
    expect(screen.queryByRole("button")).toBeNull();
  });
});
