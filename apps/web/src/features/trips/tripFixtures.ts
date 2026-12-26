import type { SavedRoute, Trip, TripRoute } from "../../model/trips";

export const route: TripRoute = {
  id: "leg1", routeId: "r1", reversed: false, status: "PLANNED", arrivedFar: false,
  origin: { name: "Quito", lat: -0.18, lon: -78.47 },
  destination: { name: "Guayaquil", lat: -2.17, lon: -79.92 },
  customerId: "c1", customerName: "Ana Torres",
};
export const second: TripRoute = { ...route, id: "leg2", routeId: "r2", reversed: true, customerId: null, customerName: null };
export const planned: Trip = {
  id: "t1", vehicleId: "v1", vehiclePlate: "PBA-1234", status: "PLANNED",
  createdAt: "2026-12-20T10:00:00Z", routes: [route],
};
export const active: Trip = {
  ...planned, id: "t2", vehiclePlate: "PBB-5678", status: "ACTIVE",
  routes: [{ ...route, status: "ACTIVE" }, second],
};
export const arrived: Trip = {
  ...active, id: "t3", vehiclePlate: "PBC-9012", status: "ARRIVED",
  routes: [{ ...route, status: "ARRIVED", arrivedFar: true }, { ...second, status: "ARRIVED" }],
};
export const savedRoute: SavedRoute = {
  id: "r1", name: "First", calculationType: "TRUCK", origin: route.origin, destination: route.destination,
  geometry: { type: "LineString", coordinates: [[-78.47, -0.18], [-79.92, -2.17]] },
};
export const savedRoutes = [savedRoute, { ...savedRoute, id: "r2", name: "Second" }];
