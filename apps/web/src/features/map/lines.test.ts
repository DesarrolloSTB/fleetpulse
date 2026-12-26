import { expect, it } from "vitest";
import { cutAt, lineKm, toLine, type Line } from "./lines";

const line: Line = [[0, 0], [0, 1], [0, 2], [0, 3]];

it("turns the points of GeoJSON around", () => {
  expect(toLine({ type: "LineString", coordinates: [[-78.5, -0.2], [-79, -1]] })).toEqual([[-0.2, -78.5], [-1, -79]]);
});

it("measures a line in kilometers", () => {
  expect(lineKm(line)).toBeCloseTo(333.6, 0);
  expect(lineKm([])).toBe(0);
});

it("cuts the line where the vehicle is, also when it is beside the road", () => {
  expect(cutAt(line, [0.05, 1.9])).toEqual({ done: line.slice(0, 3), rest: line.slice(2) });
  expect(cutAt(line, [0, 9]).rest).toHaveLength(1);
});
