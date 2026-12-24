import { afterEach, describe, expect, it } from "vitest";
import { cameBackPaid, isCheckoutUrl } from "./checkout";

describe("isCheckoutUrl", () => {
  it.each([
    ["https://checkout.stripe.test/session/1", true],
    ["http://checkout.stripe.test/session/1", false],
    ["javascript:alert(1)", false],
    ["not a url", false],
    ["", false],
    [null, false],
    [undefined, false],
  ])("checks %s -> %s", (url, valid) => {
    expect(isCheckoutUrl(url)).toBe(valid);
  });
});

describe("cameBackPaid", () => {
  afterEach(() => window.history.replaceState(null, "", "/"));

  it.each([
    ["?checkout=success", true],
    ["?checkout=cancel", false],
    ["", false],
  ])("checks %s -> %s", (search, paid) => {
    window.history.replaceState(null, "", `/${search}`);
    expect(cameBackPaid()).toBe(paid);
  });
});
