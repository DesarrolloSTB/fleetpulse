import type { components } from "@fleetpulse/api-contract";

// Trips, saved routes and customers (FTW-199), typed from the generated OpenAPI contract.
export type Place = components["schemas"]["Place"];
export type LineString = components["schemas"]["LineString"];
export type CalculationType = components["schemas"]["CalculationType"];
export type RouteRequest = components["schemas"]["RouteRequest"];
export type RouteCalculation = components["schemas"]["RouteCalculation"];
export type SavedRouteInput = components["schemas"]["SavedRouteInput"];
export type NewRouteInput = components["schemas"]["NewRouteInput"];
export type SavedRoute = components["schemas"]["SavedRoute"];
export type RouteWay = components["schemas"]["RouteWay"];
export type Customer = components["schemas"]["Customer"];
export type CustomerInput = components["schemas"]["CustomerInput"];
export type TripInput = components["schemas"]["TripInput"];
export type Trip = components["schemas"]["Trip"];
// The schema marks the fields optional, but the share endpoint fills them all.
export type ShareLink = Required<components["schemas"]["ShareLink"]>;
export type TripRoute = components["schemas"]["TripRoute"];
export type TripRouteInput = components["schemas"]["TripRouteInput"];
export type TripLine = components["schemas"]["TripLine"];
