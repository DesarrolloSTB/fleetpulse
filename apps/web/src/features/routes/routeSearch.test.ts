import { describe, expect, it } from "vitest";
import type { SavedRoute } from "../../model/trips";
import { ANY_CITY, citiesOf, findRoutes, validQuery } from "./routeSearch";

const route = (id: string, from: string, to: string, trips = 0, lastUsedAt: string | null = null): SavedRoute => ({
  id,
  name: id,
  origin: { name: from, lat: 0, lon: 0 },
  destination: { name: to, lat: 1, lon: 1 },
  calculationType: "TRUCK",
  geometry: { type: "LineString", coordinates: [] },
  trips,
  lastUsedAt,
});

const routes = [
  route("north", "Terminal, Tulcán", "Avenida Amazonas, Quito", 2, "2026-12-28T10:00:00Z"),
  route("coast", "Quito", "Guayaquil", 9, "2026-12-01T10:00:00Z"),
  route("new", "Cuenca", "Loja"),
];
const ids = (from: string, to: string) => findRoutes(routes, { from, to }).map(({ route: { id }, back }) => (back ? `${id} back` : id));

describe("findRoutes", () => {
  it("finds a route by its two cities, also for the way back", () => {
    expect(ids("Tulcán", "Quito")).toEqual(["north"]);
    expect(ids("Quito", "Tulcán")).toEqual(["north back"]);
    expect(ids("Quito", "")).toEqual(["coast", "north back"]);
    expect(ids("", "Loja")).toEqual(["new"]);
  });

  it("orders by trips, by the last trip or by name", () => {
    const order = (by: "used" | "recent" | "name") => findRoutes(routes, ANY_CITY, by).map(({ route: { id } }) => id);
    expect(order("used")).toEqual(["coast", "north", "new"]);
    expect(order("recent")).toEqual(["north", "coast", "new"]);
    expect(order("name")).toEqual(["new", "coast", "north"]);
  });
});

it("offers only the cities that have a route", () => {
  expect(citiesOf(routes)).toEqual(["Cuenca", "Guayaquil", "Loja", "Quito", "Tulcán"]);
  expect(citiesOf(routes, "Quito")).toEqual(["Guayaquil", "Tulcán"]);
  expect(citiesOf([{ ...routes[0]!, origin: { lat: 0, lon: 0 } }])).toEqual(["Quito"]);
});

it("forgets a city that has no route with the other one", () => {
  expect(validQuery(routes, { from: "Cuenca", to: "Quito" })).toEqual({ from: "Cuenca", to: "" });
  expect(validQuery(routes, { from: "Manta", to: "Quito" })).toEqual({ from: "", to: "Quito" });
});
