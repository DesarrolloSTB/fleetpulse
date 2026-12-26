import { describe, expect, it } from "vitest";
import { between, COVER, coverZoom, onScreen, viewOf, type Scene } from "./camera";
import { doneOf, ROUTES, spotOn } from "./city";

const screen = { width: 390, height: 844, middle: 260 };
const drive: Scene = { drive: true, zoom: 1.2, vehicles: [{ route: "trip", at: 0.3 }] };

describe("routes", () => {
  it("go from their first point to their last one", () => {
    expect(spotOn("trip", 0)).toMatchObject({ x: 306, y: 1307 });
    expect(spotOn("trip", 1)).toMatchObject({ x: 956, y: 397 });
    expect(spotOn("trip", 2)).toMatchObject({ x: 956, y: 397 });
  });

  it("know the part that is done", () => {
    expect(doneOf("trip", 0.5).length).toBeLessThan(ROUTES.trip.points.length);
    expect(doneOf("trip", 1)).toHaveLength(ROUTES.trip.points.length);
  });
});

describe("camera", () => {
  it("puts the vehicle in the middle, with its street up", () => {
    const view = viewOf(drive, screen);
    const { x, y, angle } = spotOn("trip", 0.3);
    expect(onScreen(view, screen, x, y)).toEqual({ x: 195, y: 260 });
    const ahead = onScreen(view, screen, x + Math.cos(angle) * 50, y + Math.sin(angle) * 50);
    expect(ahead.x).toBeCloseTo(195);
    expect(ahead.y).toBeCloseTo(200);
  });

  it("covers the whole screen, as the background of the sign-in page", () => {
    const view = viewOf(COVER, screen);
    expect(view).toMatchObject({ x: 650, y: 850, zoom: coverZoom(screen, view.turn), middle: 422, dim: 1 });
    expect(view.zoom * 1300).toBeGreaterThanOrEqual(390);
    expect(view.zoom * 1700).toBeGreaterThanOrEqual(844);
  });

  it("starts and ends in the asked views and turns the short way", () => {
    const from = { ...viewOf(COVER, screen), turn: 3 };
    const to = { ...viewOf(drive, screen), turn: -3 };
    expect(between(from, to, 0)).toEqual(from);
    expect(between(from, to, 1)).toMatchObject({ x: to.x, y: to.y, zoom: to.zoom });
    expect(between(from, to, 0.5).turn).toBeCloseTo(Math.PI);
  });
});
