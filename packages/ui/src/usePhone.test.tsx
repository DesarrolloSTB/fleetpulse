import { act, renderHook } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { usePhone } from "./usePhone";

afterEach(() => vi.unstubAllGlobals());

it("changes when the window gets as narrow as a phone", () => {
  let changed = () => {};
  const query = { matches: false, addEventListener: (_: string, listener: () => void) => (changed = listener), removeEventListener: vi.fn() };
  vi.stubGlobal("matchMedia", () => query);
  const { result, unmount } = renderHook(usePhone);
  expect(result.current).toBe(false);
  query.matches = true;
  act(() => changed());
  expect(result.current).toBe(true);
  unmount();
  expect(query.removeEventListener).toHaveBeenCalled();
});
