import { describe, expect, it } from "vitest";
import { matches } from "./SearchBox";

describe("matches", () => {
  it("ignores accents, capitals and spaces around", () => {
    expect(matches("  andres  ", "Andrés Paz")).toBe(true);
  });

  it("does not match null texts", () => {
    expect(matches("Ana", null, undefined)).toBe(false);
  });

  it("matches every text for an empty search", () => {
    expect(matches("   ", "PBA-1234")).toBe(true);
  });
});
