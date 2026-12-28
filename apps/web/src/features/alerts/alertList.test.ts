import { describe, expect, it } from "vitest";
import type { Alert } from "../../model/alert";
import { groupAlerts, matchesFilters, NO_FILTERS } from "./alertList";

const NOW = Date.parse("2026-12-26T15:00:00Z");
const alert = (id: string, startedAt: string, over: Partial<Alert> = {}): Alert => ({ id, vehicleId: "v1", type: "OVER_SPEED", startedAt, ...over });

describe("groupAlerts", () => {
  it("puts the open SOS first, and then each day of Ecuador from new to old", () => {
    const groups = groupAlerts(
      [
        alert("old", "2026-12-20T15:00:00Z"),
        // 10 PM of the 25th in Ecuador.
        alert("night", "2026-12-26T03:00:00Z"),
        alert("sos", "2026-12-24T15:00:00Z", { type: "SOS" }),
        alert("attended", "2026-12-26T13:00:00Z", { type: "SOS", closedAt: "2026-12-26T13:10:00Z" }),
        alert("new", "2026-12-26T14:00:00Z"),
      ],
      "en",
      NOW,
    );
    expect(groups.map(({ title, alerts }) => [title, ...alerts.map(({ id }) => id)])).toEqual([
      ["Emergency", "sos"],
      ["Today", "new", "attended"],
      ["Yesterday", "night"],
      ["Sunday, December 20", "old"],
    ]);
  });

  it("has no groups without alerts", () => {
    expect(groupAlerts([], "en", NOW)).toEqual([]);
  });
});

describe("matchesFilters", () => {
  const speed = alert("a", "2026-12-26T03:00:00Z");
  it.each([
    ["no filter", {}, true],
    ["its vehicle", { vehicleId: "v1" }, true],
    ["another vehicle", { vehicleId: "v2" }, false],
    ["its type", { type: "OVER_SPEED" }, true],
    ["another type", { type: "SOS" }, false],
    ["its day in Ecuador", { day: "2026-12-25" }, true],
    ["its day in UTC", { day: "2026-12-26" }, false],
    ["its vehicle and another type", { vehicleId: "v1", type: "SOS" }, false],
  ] as const)("with %s: %o is %s", (_, filters, shown) => {
    expect(matchesFilters(speed, { ...NO_FILTERS, ...filters })).toBe(shown);
  });
});
