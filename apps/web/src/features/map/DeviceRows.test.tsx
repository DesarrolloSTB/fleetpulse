import { cleanup, render, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import type { VehicleDevices } from "../../model/vehicle";
import { LanguageProvider } from "../shared/language";
import { DeviceRows } from "./DeviceRows";

const report = (minutes: number, on = true) => ({ on, lastAt: new Date(Date.now() - minutes * 60_000).toISOString() });

function rows(devices: VehicleDevices) {
  render(<LanguageProvider><DeviceRows devices={devices} /></LanguageProvider>);
  return within(screen.getByRole("list")).getAllByRole("listitem").map((row) => row.textContent);
}

describe("DeviceRows (FTW-353)", () => {
  afterEach(() => {
    cleanup();
    localStorage.clear();
  });

  it("says that both are on, and that the phone goes with the vehicle", () => {
    expect(rows({ gps: report(1), phone: report(0), phoneWithVehicle: true, phoneGivesLocation: false }))
      .toEqual(["Vehicle GPSOnGives the location", "PhoneOnWith the vehicle"]);
  });

  it("says that the driver went away with the phone", () => {
    expect(rows({ gps: report(1), phone: report(0), phoneWithVehicle: false, phoneGivesLocation: false }))
      .toEqual(["Vehicle GPSOnGives the location", "PhoneOnAway from the vehicle"]);
  });

  it("says that the phone covers a silent GPS", () => {
    expect(rows({ gps: report(12, false), phone: report(0), phoneWithVehicle: true, phoneGivesLocation: true }))
      .toEqual(["Vehicle GPSLast signal 12 min ago", "PhoneOnGives the location"]);
  });

  it("says what is off, in Spanish", () => {
    localStorage.setItem("fleetpulse-language", "es");
    expect(rows({ gps: report(1), phoneGivesLocation: false })).toEqual(["GPS del vehículoEncendidoDa la ubicación", "CelularApagado"]);
    cleanup();
    expect(rows({ phone: report(7, false), phoneWithVehicle: true, phoneGivesLocation: true }))
      .toEqual(["GPS del vehículoAún sin señal", "CelularÚltima señal hace 7 min"]);
  });
});
