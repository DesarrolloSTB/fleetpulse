import { act, cleanup, render, screen } from "@testing-library/react";
import type { Map } from "leaflet";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { liveMap } from "../map/liveMap";
import { prepareFlight } from "./flight";
import { askedTiles } from "./mapLevels";
import { Opening, type OpeningProps } from "./Opening";

// jsdom does not draw, does not move elements and does not load pictures.
const context = new Proxy({} as Record<string, unknown>, { get: (saved, name: string) => saved[name] ?? (() => {}) });
context.createRadialGradient = () => ({ addColorStop: () => {} });
const loaded = vi.fn(() => Promise.resolve());
const pictures: string[] = [];
const calm = vi.fn(() => false);
const animate = vi.fn(() => ({ pause: vi.fn(), cancel: vi.fn(), startTime: null as number | null }));

/** A live map of 390 x 844 with one vehicle, in Tulcán with zoom 14. */
function openMap() {
  const container = document.createElement("div");
  container.innerHTML = '<div class="fp-pin"></div>';
  document.querySelector(".fp-app")!.append(container);
  container.querySelector(".fp-pin")!.getBoundingClientRect = () => new DOMRect(180, 320, 30, 30);
  const min = { x: 1_190_000, y: 2_087_000, subtract: ([x, y]: number[]) => ({ x: min.x - x!, y: min.y - y! }) };
  const map = {
    getZoom: () => 14,
    getPixelBounds: () => ({ min, getCenter: () => ({ x: min.x + 195, y: min.y + 335 }) }),
    getContainer: () => container,
    getPane: () => container,
  };
  Object.assign(liveMap, { current: map as unknown as Map, placed: true });
  return liveMap.current!;
}

const pass = (millis: number) => act(() => vi.advanceTimersByTimeAsync(millis));
const box = () => document.querySelector<HTMLElement>(".fp-opening")!;
function open(props: OpeningProps) {
  const view = render(<div className="fp-app"><div className="fp-topbar" /></div>);
  const show = (next: OpeningProps) => view.rerender(<><div className="fp-app"><div className="fp-topbar" /></div><Opening {...next} /></>);
  show(props);
  return { ...view, show };
}

beforeEach(() => {
  vi.useFakeTimers();
  vi.stubGlobal("matchMedia", () => ({ matches: calm() }));
  vi.stubGlobal("Path2D", class {});
  vi.stubGlobal("Image", class { complete = true; naturalWidth = 256; decode = loaded; set src(url: string) { pictures.push(url); } });
  vi.spyOn(HTMLCanvasElement.prototype, "getContext").mockReturnValue(context as never);
  Object.assign(HTMLElement.prototype, { animate });
  Object.defineProperty(document, "timeline", { configurable: true, value: { currentTime: 1 } });
  Object.assign(window, { innerWidth: 390, innerHeight: 844 });
});
afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
  calm.mockReturnValue(false);
  loaded.mockImplementation(() => Promise.resolve());
  animate.mockClear();
  pictures.length = 0;
  askedTiles.clear();
  Object.assign(liveMap, { current: null, placed: false, covered: false });
});

describe("opening", () => {
  it("waits for the user, and then leaves when the map is not the next page", async () => {
    const onDone = vi.fn();
    const { show } = open({ kind: "start" });
    await pass(5_000);
    expect(box().dataset.phase).toBe("wait");
    expect(screen.getByRole("status").textContent).toBe("Signing in…");
    show({ kind: "start", ready: true, onDone });
    expect(screen.getByRole("status").textContent).toBe("Getting your vehicles…");
    await pass(100);
    expect(box().dataset.phase).toBe("logo");
    await pass(1_000);
    expect(box().dataset.phase).toBe("leaving");
    expect(onDone).not.toHaveBeenCalled();
    await pass(400);
    expect(onDone).toHaveBeenCalledOnce();
  });

  it("completes the turn of the lanes before the logo opens", async () => {
    open({ kind: "start", ready: true });
    const turn = (type: "animationstart" | "animationiteration") => box()[`on${type}`]!({ type, animationName: "fp-lane" } as AnimationEvent);
    turn("animationstart");
    await pass(3_000);
    expect(box().dataset.phase).toBe("wait");
    turn("animationiteration");
    await pass(100);
    expect(box().dataset.phase).toBe("logo");
  });

  it("shows the F after the sign-in before the logo opens", async () => {
    open({ kind: "login", ready: true });
    await pass(950);
    expect(box().dataset.phase).toBe("wait");
    await pass(100);
    expect(box().dataset.phase).toBe("logo");
  });

  it.each([["the page is only loaded again", "again", false], ["the user asked for less movement", "login", true]] as const)("does not play when %s", async (_why, kind, less) => {
    calm.mockReturnValue(less);
    const { show } = open({ kind });
    openMap();
    show({ kind, ready: true, flies: true });
    await pass(100);
    expect(box().dataset.phase).toBe("leaving");
    expect(pictures).toEqual([]);
  });

  it.each(["start", "login"] as const)("flies to the live map from %s, and leaves nothing behind", async (kind) => {
    const onDone = vi.fn();
    const { show, unmount } = open({ kind });
    openMap();
    show({ kind, ready: true, flies: true, onDone });
    expect(liveMap.covered).toBe(true);
    await pass(kind === "login" ? 2_300 : 1_400);
    expect(box().dataset.phase).toBe("flight");
    await pass(1_600);
    const app = document.querySelector<HTMLElement>(".fp-app")!;
    expect(app.dataset.arriving).toBe("");
    // The bar and the vehicle, outside until their turn.
    expect(animate).toHaveBeenCalledTimes(2);
    const [bar, vehicle] = animate.mock.results.map(({ value }) => value as { startTime: number | null });
    // The bar waits until the camera arrives, and the vehicle until the bar is in its place.
    expect(bar!.startTime).toBeNull();
    await pass(600);
    expect(bar!.startTime).toBe(1);
    expect(vehicle!.startTime).toBeNull();
    await pass(900);
    expect(vehicle!.startTime).toBe(1);
    expect(box().hidden).toBe(true);
    await pass(800);
    expect(onDone).toHaveBeenCalled();
    unmount();
    expect(app.dataset.arriving).toBeUndefined();
    expect(liveMap.covered).toBe(false);
  });

  it.each([["the logo", 700], ["the flight", 1_500]])("leaves when the user goes back to another page during %s", async (_when, millis) => {
    const onDone = vi.fn();
    const { show } = open({ kind: "start" });
    openMap();
    show({ kind: "start", ready: true, flies: true, onDone });
    await pass(millis);
    Object.assign(liveMap, { current: null, placed: false });
    await pass(1_000);
    expect(onDone).toHaveBeenCalled();
  });

  it("does not wait for ever for the pictures or for the vehicles", async () => {
    loaded.mockImplementation(() => new Promise(() => {}));
    const { show } = open({ kind: "login" });
    openMap();
    liveMap.placed = false;
    show({ kind: "login", ready: true, flies: true });
    await pass(2_400);
    expect(pictures).toEqual([]);
    await pass(2_400);
    expect(box().dataset.phase).toBe("wait");
    await pass(500);
    expect(box().dataset.phase).toBe("logo");
    await pass(1_200);
    expect(box().dataset.phase).toBe("flight");
  });

  it("goes at once to the app with a touch, but not before it is ready", () => {
    const onDone = vi.fn();
    const { show } = open({ kind: "start", onDone });
    box().onpointerdown!({} as PointerEvent);
    expect(onDone).not.toHaveBeenCalled();
    show({ kind: "start", ready: true, onDone });
    box().onpointerdown!({} as PointerEvent);
    expect(onDone).toHaveBeenCalledOnce();
  });
});

describe("flight", () => {
  it("ends exactly on the live map, with the vehicles in their place", () => {
    open({ kind: "start" });
    const flight = prepareFlight(openMap(), 390, 844);
    expect(flight.viewAt(1)).toMatchObject({ x: 1_190_195, y: 2_087_422, scale: 1 });
    expect(flight.viewAt(1).turn).toBeCloseTo(0);
    expect(flight.vehiclesAt(1)).toEqual([{ x: 195, y: 335 }]);
    // From a province: the vehicles start in the middle.
    expect(flight.viewAt(0).scale).toBeCloseTo(2 ** -5.7);
    expect(flight.vehiclesAt(0)[0]!.y).toBeCloseTo(422, 0);
    expect(new Set(pictures.map((url) => url.split("/")[3]))).toEqual(new Set(["8", "10", "12", "14"]));
  });

  it("asks for each picture one time when the welcome prepared the same flight (FTW-305)", () => {
    open({ kind: "start" });
    const map = openMap();
    prepareFlight(map, 390, 844);
    const { length } = pictures;
    expect(length).toBeGreaterThan(0);
    prepareFlight(map, 390, 844);
    expect(pictures).toHaveLength(length);
  });
});
