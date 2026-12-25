import { act, cleanup, render, renderHook, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { CityMap } from "./CityMap";
import { StepCard, type CardId } from "./StepCard";
import { INTRO, stepsFor, type Step } from "./steps";
import { WORDS } from "./texts";
import { useLeaving } from "./useLeaving";

// jsdom does not draw: this canvas only remembers what it was asked to draw.
const drawn = { maps: 0, texts: [] as string[] };
const context = new Proxy({} as Record<string, unknown>, {
  get: (saved, name: string) => saved[name] ?? (() => {}),
});
Object.assign(context, {
  createRadialGradient: () => ({ addColorStop: () => {} }),
  measureText: () => ({ width: 50 }),
  drawImage: () => drawn.maps++,
  fillText: (text: string) => drawn.texts.push(text),
});
const still = vi.fn(() => false);
const copy = { current: null };
const allow = ["location", "notifications", "battery", "maker"] as const;
const all: Step[] = [
  ...INTRO,
  ...stepsFor({ role: "DRIVER", plan: "FLEET" }, allow),
  ...stepsFor({ role: "ACCOUNT_ADMIN", plan: "FLEET" }, []),
  ...stepsFor({ role: "VEHICLE_OWNER", plan: "FLEET" }, []),
  ...stepsFor({ role: "ACCOUNT_ADMIN", plan: "PERSONAL" }, []),
];

beforeEach(() => {
  vi.useFakeTimers();
  vi.stubGlobal("matchMedia", () => ({ matches: still() }));
  vi.stubGlobal("Image", class extends EventTarget { complete = true; src = ""; });
  vi.spyOn(HTMLCanvasElement.prototype, "getContext").mockReturnValue(context as never);
  vi.spyOn(HTMLElement.prototype, "clientWidth", "get").mockReturnValue(390);
  vi.spyOn(HTMLElement.prototype, "clientHeight", "get").mockReturnValue(844);
  Object.assign(drawn, { maps: 0, texts: [] });
});
afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
  still.mockReturnValue(false);
  delete document.documentElement.dataset.theme;
});

describe("map of the welcome", () => {
  it("says when the square of the logo is on the truck, once", () => {
    const onLand = vi.fn();
    render(<CityMap scene={INTRO[0]!.scene} copy={copy} seed={{ x: 100, y: 400, size: 8 }} onLand={onLand} />);
    vi.advanceTimersByTime(1_200);
    expect(onLand).not.toHaveBeenCalled();
    vi.advanceTimersByTime(2_000);
    expect(onLand).toHaveBeenCalledOnce();
  });

  it.each(["light", "dark"])("draws every window in %s mode, with the names of the vehicles", (theme) => {
    document.documentElement.dataset.theme = theme;
    const view = render(<CityMap scene={all[0]!.scene} copy={copy} />);
    for (const { scene } of all) {
      view.rerender(<CityMap scene={scene} copy={copy} />);
      vi.advanceTimersByTime(1_700);
    }
    expect(new Set(drawn.texts)).toEqual(new Set(["Truck 01", "Truck 02", "Truck 03", "Driver", "Owner"]));
  });

  it("does not move with reduced motion, and draws again when the phone turns", () => {
    still.mockReturnValue(true);
    render(<CityMap scene={INTRO[1]!.scene} copy={copy} />);
    vi.advanceTimersByTime(1_000);
    expect(drawn.maps).toBe(1);
    window.dispatchEvent(new Event("resize"));
    vi.advanceTimersByTime(1_000);
    expect(drawn.maps).toBe(2);
  });
});

describe("cards of the welcome", () => {
  it.each([
    ["live", "Live"], ["offRoute", "Off route alert"], ["tooFast", "Speed alert"], ["link", "Your delivery"], ["idle", "Not sharing"], ["notification", "Stop"],
    ["clock", "14:32"], ["maker", "Works in the background"], ["speed", "42 km/h"], ["stats", "412 km"], ["source", "This phone"],
  ] satisfies [CardId, string][])("%s shows its example", (id, text) => {
    render(<StepCard id={id} words={WORDS.en} />);
    expect(screen.getByText(text)).toBeTruthy();
  });
});

it("keeps the opening until the logo is complete, and then while it leaves", () => {
  const { result, rerender } = renderHook(({ here }) => useLeaving(here, 1_000, 450), { initialProps: { here: true } });
  const pass = (millis: number) => act(() => vi.advanceTimersByTime(millis));
  pass(400);
  rerender({ here: false });
  pass(500);
  expect(result.current).toBe("here");
  pass(100);
  expect(result.current).toBe("leaving");
  pass(450);
  expect(result.current).toBe("gone");
});
