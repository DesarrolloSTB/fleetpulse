import { describe, expect, it } from "vitest";
import { timeLabel } from "./dateTime";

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
