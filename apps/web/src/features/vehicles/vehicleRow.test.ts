import { describe, expect, it } from "vitest";
import type { Vehicle } from "../../model/vehicle";
import { timeLabel } from "../shared/format";
import { engineText, movementText, reportsNow, signalText, toVehicleRow } from "./vehicleRow";

const base: Vehicle = {
  id: "7f1c2b9e-0000-4000-8000-000000000001",
  plate: "PBA-1234",
  model: "Toyota Hilux",
  type: "TRUCK",
  device: { imei: "359710045678901", type: "GT06" },
};

describe("toVehicleRow", () => {
  it("maps an online vehicle with speed and last position", () => {
    const row = toVehicleRow({ ...base, live: { status: "ONLINE", lat: -2.19, lon: -79.88, speed: 42.6, recordedAt: "2026-12-02T15:30:00Z" } });
    expect(row).toMatchObject({
      plate: "PBA-1234",
      model: "Toyota Hilux",
      deviceType: "GT06",
      status: "online",
      speed: "43 km/h",
    });
    expect(row.lastPosition).not.toBe("Never reported");
  });

  it("says the GPS is pending until it has an IMEI or a phone id (FTW-193)", () => {
    const pending = (type: "GT06" | "PHONE") =>
      toVehicleRow({ ...base, device: { type, installationStatus: "PENDING" } }).pending;
    expect(pending("GT06")).toBe("GPS installation pending");
    expect(pending("PHONE")).toBe("Phone not linked");
    expect(toVehicleRow({ ...base, device: { ...base.device, installationStatus: "INSTALLED" } }).pending).toBeUndefined();
  });

  it("shows Parked, without the speed from before the stop", () => {
    const row = toVehicleRow({ ...base, live: { status: "PARKED", lat: 0, lon: 0, speed: 12, recordedAt: "2026-12-01T10:00:00Z" } });
    expect(row).toMatchObject({ status: "parked", speed: "0 km/h", kmh: 0 });
  });

  it("keeps the coordinates and formats each stopped vehicle time separately", () => {
    const live = { lat: -2, lon: -78, recordedAt: "2026-12-01T10:00:00Z", stoppedAt: "2026-12-02T15:15:00Z" };
    const row = toVehicleRow({ ...base, live: { ...live, status: "TRACKING_STOPPED" } });
    expect(row).toMatchObject({ status: "stopped", position: [-2, -78],
      stoppedAt: timeLabel(live.stoppedAt), lastPosition: timeLabel(live.recordedAt) });
  });

  it("uses the no signal badge for an unknown status", () => {
    const live = { lat: 0, lon: 0, recordedAt: "2026-12-01T10:00:00Z", status: "FUTURE_STATUS" };
    expect(toVehicleRow({ ...base, live } as Vehicle).status).toBe("offline");
  });

  it("shows No signal when the vehicle has no signal", () => {
    const row = toVehicleRow({ ...base, live: { status: "NO_SIGNAL", lat: 0, lon: 0, recordedAt: "2026-12-01T10:00:00Z" } });
    expect(row.status).toBe("offline");
    expect(row.speed).toBe("—");
  });

  it.each(["NO_SIGNAL", "TRACKING_STOPPED"] as const)("says that the speed is the last one with %s", (status) => {
    const row = toVehicleRow({ ...base, live: { status, lat: 0, lon: 0, speed: 42, recordedAt: "2026-12-01T10:00:00Z" } });
    expect(row.speed).toBe("Last 42 km/h");
    expect(row.kmh).toBe(42);
    expect(reportsNow(row)).toBe(false);
  });

  it("shows No data when the device never reported", () => {
    const row = toVehicleRow(base);
    expect(row.status).toBe("no-data");
    expect(row.speed).toBe("—");
    expect(row.lastPosition).toBe("Never reported");
  });

  it("does not break on an invalid date", () => {
    const row = toVehicleRow({ ...base, live: { status: "ONLINE", lat: 0, lon: 0, speed: 0, recordedAt: "not-a-date" } });
    expect(row.lastPosition).toBe("—");
    expect(row.speed).toBe("0 km/h");
  });

  it.each([
    [{ battery: 87 }, "87%"],
    [{ battery: 0, powered: true }, "0%"],
    [{ battery: 100, powered: false }, "No power"],
    [{}, "—"],
  ])("shows the battery of %o as %s", (status, text) => {
    const live = { lat: 0, lon: 0, recordedAt: "2026-12-10T10:00:00Z", ...status };
    expect(toVehicleRow({ ...base, live }).battery).toBe(text);
  });

  it("keeps the signals of the device, and shows a dash for one that it does not report", () => {
    const live = { lat: 0, lon: 0, recordedAt: "2026-12-10T10:00:00Z", gpsSignal: "NONE" } as const;
    const row = toVehicleRow({ ...base, live });
    expect(signalText(row.gpsSignal)).toBe("None");
    expect(signalText(row.mobileSignal)).toBe("—");
  });

  it.each([
    ["ONLINE", true, "Moving"],
    ["ONLINE", false, "Stopped"],
    ["PARKED", true, undefined],
    ["NO_SIGNAL", true, undefined],
  ] as const)("a vehicle %s with moving %s says %s", (status, moving, text) => {
    const live = { status, lat: 0, lon: 0, recordedAt: "2026-12-10T10:00:00Z", movement: { moving, since: "2026-12-10T09:00:00Z" } };
    expect(movementText(toVehicleRow({ ...base, live }))).toBe(text);
  });

  it("maps the engine state, and leaves it empty when the device does not report it", () => {
    const live = { online: true, lat: 0, lon: 0, recordedAt: "2026-12-10T10:00:00Z" };
    expect(toVehicleRow({ ...base, live: { ...live, ignition: true } }).ignition).toBe(true);
    expect(toVehicleRow({ ...base, live: { ...live, ignition: false } }).ignition).toBe(false);
    expect(toVehicleRow({ ...base, live }).ignition).toBeNull();
    expect(toVehicleRow(base).ignition).toBeNull();
  });
});

it("writes the row in Spanish (FTW-315)", () => {
  const live = { lat: 0, lon: 0, speed: 60, powered: false, recordedAt: "2026-12-01T15:00:00Z" };
  const row = toVehicleRow({ ...base, live: { ...live, status: "NO_SIGNAL" } }, "es");
  expect(row.speed).toBe("Última: 60 km/h");
  expect(row.battery).toBe("Sin energía");
  expect(row.lastPosition).toContain("1 dic 2026");
  expect(toVehicleRow(base, "es").lastPosition).toBe("Nunca reportó");
  expect(engineText(true, "es")).toBe("Encendido");
});
