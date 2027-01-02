import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import type { Line } from "../map/lines";
import { timeLeft, TripProgress } from "./TripProgress";

const LINE: Line = [[0, -78], [0, -77], [0, -76]];
const inMinutes = (minutes: number) => new Date(Date.now() + minutes * 60_000).toISOString();

describe("TripProgress", () => {
  afterEach(cleanup);

  it("says the kilometers and the time that are left", () => {
    render(<TripProgress line={LINE} position={[0, -77]} expectedArrival={inMinutes(225)} />);
    expect(screen.getByText("50 % of 222 km")).toBeTruthy();
    expect(screen.getByText("111 km left · 3 h 45 min")).toBeTruthy();
  });

  it("says only the kilometers when nobody knows the time", () => {
    render(<TripProgress line={LINE} position={[0, -77]} expectedArrival={null} />);
    expect(screen.getByText("111 km left")).toBeTruthy();
  });

  it("has the time in place of the part in a small place", () => {
    const { rerender } = render(<TripProgress line={LINE} position={[0, -77]} expectedArrival={inMinutes(20)} short />);
    expect(screen.getByText("20 min")).toBeTruthy();
    rerender(<TripProgress line={LINE} position={[0, -77]} short />);
    expect(screen.getByText("50 %")).toBeTruthy();
  });

  it("does not say an arrival that already passed", () => {
    expect(timeLeft(inMinutes(-5))).toBeUndefined();
    expect(timeLeft(undefined)).toBeUndefined();
  });
});
