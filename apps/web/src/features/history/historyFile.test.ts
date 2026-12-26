import { expect, it } from "vitest";
import { route } from "../trips/tripFixtures";
import { historySheets, type History } from "./historyFile";

const history: History = {
  trips: [{
    id: "t", vehicleId: "v", vehiclePlate: "PBA-1234", status: "ENDED", createdAt: "2026-12-20T10:00:00Z",
    routes: [{ ...route, status: "ARRIVED", customerName: "=1+1", startedAt: "2026-12-21T04:30:00Z", arrivedAt: "2026-12-21T06:00:00Z" }],
  }],
  days: [{ plate: "PBA-1234", stats: [{ date: "2026-12-20", distanceKm: 12.34, movingMinutes: 30, maxSpeedKmh: 80, alertCount: 2 }] }],
  alerts: [{ plate: "PBA-1234", alert: { id: "a", vehicleId: "v", type: "OVER_SPEED", value: "95 km/h", startedAt: "2026-12-20T12:00:00Z" } }],
};
const values = (sheet: number) => historySheets(history)[sheet]!.data[1]!.map((cell) => (cell as { value: unknown } | null)?.value);

it("writes real dates in the time of Ecuador and real numbers", () => {
  expect(values(0)).toEqual(["PBA-1234", "Quito → Guayaquil", "=1+1", "Arrived", new Date("2026-12-20T23:30:00Z"), new Date("2026-12-21T01:00:00Z")]);
  expect(values(1)).toEqual(["PBA-1234", new Date("2026-12-20"), 12.34, 30, 80, 2]);
  expect(values(2)).toEqual(["PBA-1234", "Speed limit exceeded", "95 km/h", new Date("2026-12-20T07:00:00Z"), undefined]);
});

it("leaves out the trips of an account that has none", () => {
  expect(historySheets({ ...history, trips: undefined }).map(({ sheet }) => sheet)).toEqual(["Days", "Alerts"]);
});

it("writes a name of the user as a text, never as a formula", () => {
  expect(historySheets(history)[0]!.data[1]![2]).toEqual({ value: "=1+1", type: String });
});
