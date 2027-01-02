import { describe, expect, it } from "vitest";
import { addressLines, shortAddress } from "./format";

describe("address formatting", () => {
  it("uses the city when an address has no street", () => {
    const address = { area: "Calpi", city: "Riobamba", province: "Chimborazo" };
    expect(addressLines(address, "en")).toEqual(["Riobamba", "Calpi, Chimborazo"]);
    expect(shortAddress(address, "en")).toBe("Riobamba");
  });

  it("formats an address without a city", () => {
    const address = { street: "Panamericana Sur", area: "Calpi", province: "Chimborazo" };
    expect(addressLines(address, "en")).toEqual(["Panamericana Sur", "Calpi, Chimborazo"]);
    expect(shortAddress(address, "en")).toBe("Panamericana Sur");
  });

  it("shows a repeated area and city only once", () => {
    const address = { street: "Panamericana Sur", area: "Riobamba", city: "Riobamba", province: "Chimborazo" };
    expect(addressLines(address, "en")).toEqual(["Panamericana Sur", "Riobamba, Chimborazo"]);
    expect(shortAddress(address, "en")).toBe("Panamericana Sur, Riobamba");
  });
});
