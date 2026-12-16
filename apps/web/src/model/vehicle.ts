import type { components } from "@fleetpulse/api-contract";

export type GpsDevice = components["schemas"]["GpsDevice"];
export type DeviceType = GpsDevice["type"];
export type LiveState = components["schemas"]["LiveState"];
export type Vehicle = components["schemas"]["Vehicle"];
export type VehicleInput = components["schemas"]["VehicleInput"];
