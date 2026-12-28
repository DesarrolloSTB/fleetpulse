import type { components } from "@fleetpulse/api-contract";

export type GpsDevice = components["schemas"]["GpsDevice"];
export type DeviceType = GpsDevice["type"];
export type LiveState = components["schemas"]["LiveState"];
export type Signal = components["schemas"]["Signal"];
export type Movement = components["schemas"]["Movement"];
export type VehicleDevices = components["schemas"]["VehicleDevices"];
export type VehicleState = components["schemas"]["VehicleState"];
export type Vehicle = components["schemas"]["Vehicle"];
export type VehicleInput = components["schemas"]["VehicleInput"];
export type VehicleUpdateInput = components["schemas"]["VehicleUpdateInput"];
// Vehicle share links (FTW-179), shared by the dialog of FTW-181. The schema marks the fields
// optional, but every answer fills them all: the dialog needs them, so they are Required here.
export type ShareLink = Required<Omit<components["schemas"]["ShareLink"], "customerName" | "customerHasEmail">>;
export type ShareLinkInput = components["schemas"]["ShareLinkInput"];
