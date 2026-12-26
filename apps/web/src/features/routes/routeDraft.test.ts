import { expect, it } from "vitest";
import { savedRoute } from "../trips/tripFixtures";
import { draftOf, EMPTY_DRAFT, pathLabel, toRouteInput, withPoint } from "./routeDraft";

const quito = { lat: -0.18, lon: -78.47 };
const tulcan = { lat: 0.81, lon: -77.71 };

it("takes the start, then the destination, and a third tap starts again", () => {
  const first = withPoint(EMPTY_DRAFT, tulcan);
  const second = withPoint(first, quito);
  expect(first).toMatchObject({ origin: tulcan, destination: null });
  expect(second).toMatchObject({ origin: tulcan, destination: quito });
  expect(withPoint({ ...second, from: "Tulcán", to: "Quito" }, quito)).toMatchObject({ origin: quito, destination: null, from: "", to: "" });
});

it("needs the names of the two places, and makes the name of the route with them", () => {
  const drawn = { ...EMPTY_DRAFT, origin: tulcan, destination: quito, from: " Tulcán ", to: "Quito" };
  expect(toRouteInput(drawn)).toEqual({
    name: "Tulcán → Quito",
    origin: { name: "Tulcán", ...tulcan },
    destination: { name: "Quito", ...quito },
    calculationType: "TRUCK",
  });
  expect(toRouteInput({ ...drawn, name: "By the lake" })!.name).toBe("By the lake");
  expect(toRouteInput({ ...drawn, to: " " })).toBeNull();
  expect(toRouteInput({ ...drawn, destination: null })).toBeNull();
});

it("opens a saved route with everything it has", () => {
  expect(draftOf(savedRoute)).toMatchObject({ name: "First", from: "Quito", to: "Guayaquil", type: "TRUCK" });
  expect(pathLabel(savedRoute)).toBe("Quito → Guayaquil");
});
