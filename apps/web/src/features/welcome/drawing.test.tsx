import { cleanup, render, screen } from "@testing-library/react";
import { createRef } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { Wordmark } from "@fleetpulse/ui";
import { COVER } from "./camera";
import { CityMap } from "./CityMap";
import { cityMaps, themeOf } from "./paint";
import { StepCard, type CardId } from "./StepCard";
import { INTRO, stepsFor, type Step } from "./steps";
import { WORDS } from "./texts";

// jsdom does not draw: this canvas only remembers what it was asked to draw.
const drawn = { maps: 0, texts: [] as string[] };
const context = new Proxy({} as Record<string, unknown>, {
  get: (saved, name: string) => saved[name] ?? (() => {}),
});
Object.assign(context, {
  fill: () => {},
  createRadialGradient: () => ({ addColorStop: () => {} }),
  measureText: () => ({ width: 50 }),
  drawImage: () => drawn.maps++,
  fillText: (text: string) => drawn.texts.push(text),
});
const still = vi.fn(() => false);
const copy = { current: null };
const mark = createRef<HTMLDivElement>();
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
  vi.stubGlobal("Image", class extends EventTarget { complete = true; naturalWidth = 1; src = ""; });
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
  it("starts with the three trucks that build the logo, and then only the city stays", () => {
    vi.stubGlobal("Path2D", class {});
    render(<><div ref={mark}><Wordmark /></div><CityMap scene={COVER} copy={copy} logo={mark} /></>);
    const shapes = vi.spyOn(context as { fill: (shape?: unknown) => void }, "fill");
    vi.advanceTimersByTime(1_000);
    expect(shapes).toHaveBeenCalledWith(expect.any(Path2D));
    vi.advanceTimersByTime(3_000);
    shapes.mockClear();
    vi.advanceTimersByTime(500);
    expect(shapes).not.toHaveBeenCalledWith(expect.any(Path2D));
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
    // A picture that did not arrive is not drawn: the browser gives an error.
    Object.assign(cityMaps()[themeOf()], { naturalWidth: 0 });
    window.dispatchEvent(new Event("resize"));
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
