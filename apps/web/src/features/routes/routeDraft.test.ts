import { expect, it } from "vitest";
import { savedRoute } from "../trips/tripFixtures";
import { draftOf, EMPTY_DRAFT, named, nextEnd, ownName, pathLabel, placeOf, routeName, toRouteInput } from "./routeDraft";

const quito = { lat: -0.18, lon: -78.47 };
const tulcan = { lat: 0.81, lon: -77.71 };

it("asks for the start, then for the destination, and later only for the end that the person chooses", () => {
  const first = { ...EMPTY_DRAFT, origin: tulcan };
  const both = { ...first, destination: quito };
  expect(nextEnd(EMPTY_DRAFT, null)).toBe("origin");
  expect(nextEnd(EMPTY_DRAFT, "destination")).toBe("destination");
  expect(nextEnd(first, null)).toBe("destination");
  expect(nextEnd(both, null)).toBeNull();
  expect(nextEnd(both, "origin")).toBe("origin");
});

it("names a place with its street and its city, or with what is near", () => {
  expect(named(tulcan, { street: "Olmedo", nearPlace: "Parque Central", city: "Tulcán" })).toMatchObject({ name: "Olmedo, Tulcán", city: "Tulcán" });
  expect(named(tulcan, { nearPlace: "Parque Central" })!.name).toBe("Parque Central");
  expect(named(tulcan)!.name).toBe("");
  expect(named({ ...tulcan, name: "Our yard" }, { street: "Olmedo", city: "Tulcán" })).toMatchObject({ name: "Our yard", city: "Tulcán" });
  expect(named(null)).toBeNull();
});

it("names a place of the search without saying the city two times", () => {
  expect(placeOf({ name: "Quitumbe", city: "Quito", province: "Pichincha", ...quito })).toMatchObject({ name: "Quitumbe, Quito", city: "Quito", found: true });
  expect(placeOf({ name: "Tulcán", province: "Carchi", ...tulcan })).toMatchObject({ name: "Tulcán", city: "Tulcán" });
});

it("names the route with its two cities, or with the places when the city is the same", () => {
  const start = { ...tulcan, name: "Olmedo, Tulcán", city: "Tulcán" };
  const end = { ...quito, name: "Quitumbe, Quito", city: "Quito" };
  expect(routeName(start, end)).toBe("Tulcán - Quito");
  expect(routeName({ ...start, city: "Quito" }, end)).toBe("Olmedo, Tulcán - Quitumbe, Quito");
  expect(routeName(start, { ...end, name: "" })).toBe("");
});

it("needs the names of the two places", () => {
  const drawn = { ...EMPTY_DRAFT, origin: { ...tulcan, name: " Tulcán ", found: true }, destination: { ...quito, name: "Quito" } };
  expect(toRouteInput(drawn)).toEqual({
    name: "Tulcán - Quito",
    origin: { name: "Tulcán", ...tulcan },
    destination: { name: "Quito", ...quito },
    calculationType: "TRUCK",
  });
  expect(toRouteInput({ ...drawn, name: "By the lake" })!.name).toBe("By the lake");
  expect(toRouteInput({ ...drawn, name: " " })!.name).toBe("Tulcán - Quito");
  expect(toRouteInput({ ...drawn, destination: { ...quito, name: " " } })).toBeNull();
  expect(toRouteInput({ ...drawn, destination: null })).toBeNull();
});

it("opens a saved route with everything it has", () => {
  expect(draftOf(savedRoute)).toMatchObject({ name: "First", origin: { name: "Quito" }, destination: { name: "Guayaquil" }, type: "TRUCK" });
  expect(pathLabel(savedRoute)).toBe("Quito - Guayaquil");
});

it("says the name of a route only when it is more than its two places, also with the arrow of before", () => {
  expect(ownName({ ...savedRoute, name: "Quito → Guayaquil" })).toBe("");
  expect(ownName({ ...savedRoute, name: "By the coast" })).toBe("By the coast");
});
