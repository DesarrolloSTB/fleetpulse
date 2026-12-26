import { describe, expect, it } from "vitest";
import { dayLine } from "./dayLine";

const at = (minute: number, lat: number) => ({ lat, lon: -78.5, recordedAt: new Date(Date.UTC(2026, 11, 26, 13, minute)).toISOString() });

describe("dayLine", () => {
  it("finds the stops of the day with their time", () => {
    // It drives, waits 38 minutes at one place with a GPS that moves some meters, and drives again.
    const points = [at(0, -0.2), at(5, -0.21), at(6, -0.22), at(20, -0.2201), at(44, -0.22005), at(45, -0.23), at(46, -0.24)];
    const line = dayLine(points);
    expect(line?.start).toBe(points[0]!.recordedAt);
    expect(line?.stops).toEqual([{ ...points[2], until: points[4]!.recordedAt, minutes: 38 }]);
    expect(line?.waiting).toBeUndefined();
  });

  it("starts when the vehicle leaves the place where it was at midnight", () => {
    const points = [at(0, -0.2), at(50, -0.2), at(51, -0.21), at(52, -0.22)];
    expect(dayLine(points)).toEqual({ start: points[1]!.recordedAt, stops: [], waiting: undefined });
  });

  it("knows that the vehicle is still in its last stop", () => {
    const points = [at(0, -0.2), at(1, -0.21), at(2, -0.22), at(30, -0.22)];
    expect(dayLine(points)).toMatchObject({ stops: [], waiting: { recordedAt: points[2]!.recordedAt, minutes: 28 } });
  });

  it("does not count a traffic light, or a part of the road without signal", () => {
    expect(dayLine([at(0, -0.2), at(4, -0.2), at(5, -0.21), at(40, -0.4)])).toMatchObject({ stops: [], waiting: undefined });
  });

  it("has no line when the vehicle did not move", () => {
    expect(dayLine([])).toBeNull();
    expect(dayLine([at(0, -0.2), at(55, -0.2)])).toBeNull();
  });
});
