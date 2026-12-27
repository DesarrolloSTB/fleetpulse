import { describe, expect, it } from "vitest";
import { clockLabel, hourLabel, timeAgo, timeLabel } from "./dateTime";

// Some versions of Intl put a narrow space before AM and PM.
const plain = (text: string) => text.replace(/\s/g, " ");

describe("timeLabel", () => {
  it.each([
    ["2026-12-26T04:59:59Z", "Dec 25, 2026, 11:59 PM"],
    ["2026-12-26T05:00:00Z", "Dec 26, 2026, 12:00 AM"],
    ["2027-01-01T04:30:00Z", "Dec 31, 2026, 11:30 PM"],
  ])("writes %s in the time of Ecuador, without seconds", (iso, text) => {
    expect(plain(timeLabel(iso))).toBe(text);
  });

  it("does not break on an invalid date", () => {
    expect(timeLabel("not-a-date")).toBe("—");
  });
});

it("writes only the hour of an event of the day", () => {
  expect(plain(hourLabel("2026-12-26T04:59:41Z"))).toBe("11:59 PM");
});

it("keeps the seconds in the clock of the player", () => {
  expect(plain(clockLabel("2026-12-26T04:59:41Z"))).toBe("11:59:41 PM");
});

describe("timeAgo", () => {
  const now = Date.parse("2026-12-23T12:00:00Z");
  it.each([
    ["2026-12-23T11:59:50Z", "now"],
    ["2026-12-23T11:55:00Z", "5 min ago"],
    ["2026-12-23T09:00:00Z", "3 hr ago"],
    ["2026-12-22T12:00:00Z", "yesterday"],
    ["2026-12-18T12:00:00Z", "5 days ago"],
    ["not-a-date", "—"],
  ])("says how old %s is: %s", (iso, text) => {
    expect(timeAgo(iso, "en", now)).toBe(text);
  });
});

it("writes in Spanish when the app is in Spanish", () => {
  const now = Date.parse("2026-12-26T05:00:00Z");
  expect(plain(timeLabel("2026-12-26T04:59:41Z", "es"))).toBe("25 dic 2026, 11:59 p. m.");
  expect(plain(hourLabel("2026-12-26T04:59:41Z", "es"))).toBe("11:59 p. m.");
  expect(plain(clockLabel("2026-12-26T04:59:41Z", "es"))).toBe("11:59:41 p. m.");
  expect(timeAgo("2026-12-26T04:59:41Z", "es", now)).toBe("ahora");
  expect(timeAgo("2026-12-26T04:55:00Z", "es", now)).toBe("hace 5 min");
  expect(timeAgo("2026-12-25T05:00:00Z", "es", now)).toBe("ayer");
});
