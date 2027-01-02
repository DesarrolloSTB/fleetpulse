import type { Map } from "leaflet";
import { afterEach, describe, expect, it, vi } from "vitest";
import { freeArea, placeCard } from "./placeCard";

describe("placeCard (FTW-243)", () => {
  const computer = { left: 0, top: 76, right: 800, bottom: 700 };
  const phone = { left: 0, top: 149, right: 360, bottom: 600 };
  const big = { width: 270, height: 260 };
  const small = { width: 210, height: 180 };

  it.each([
    ["left", { x: 700, y: 380 }, { x: -165, y: 0 }],
    ["right", { x: 100, y: 380 }, { x: 165, y: 0 }],
    ["top", { x: 400, y: 660 }, { x: 0, y: -160 }],
    ["bottom", { x: 400, y: 100 }, { x: 0, y: 160 }],
  ])("goes to the %s when that side has more space", (_side, marker, place) => {
    expect(placeCard(marker, computer, big)).toEqual(place);
  });

  it("does not go under the top bar or out of the map", () => {
    expect(placeCard({ x: 790, y: 90 }, computer, big).y).toBe(128);
    expect(placeCard({ x: 790, y: 690 }, computer, big).y).toBe(-132);
  });

  it("stays inside a narrow screen", () => {
    expect(placeCard({ x: 350, y: 500 }, phone, small)).toEqual({ x: -107, y: -120 });
    expect(placeCard({ x: 10, y: 200 }, phone, small)).toEqual({ x: 107, y: 120 });
  });

  it("covers a part of the marker before it leaves a small screen", () => {
    expect(placeCard({ x: 190, y: 262 }, { left: 0, top: 155, right: 320, bottom: 467 }, small).y).toBe(103);
  });

  it("goes to the middle when the map is lower than the card", () => {
    expect(placeCard({ x: 600, y: 120 }, { left: 0, top: 72, right: 800, bottom: 270 }, small).y).toBe(51);
  });
});

describe("freeArea (FTW-243)", () => {
  const box = (top: number, right: number, bottom: number, left: number) => ({ top, right, bottom, left }) as DOMRect;
  const map = { getContainer: () => ({ getBoundingClientRect: () => box(0, 1280, 900, 600) }) } as unknown as Map;

  afterEach(() => {
    document.body.innerHTML = "";
    vi.restoreAllMocks();
  });

  it("leaves out the top bar, the panel and the bottom bar", () => {
    document.body.innerHTML = '<header class="fp-topbar"></header><aside class="fp-vehicle-panel fp-glass"></aside><nav class="fp-tabbar"></nav>';
    const boxes = [box(12, 1268, 76, 612), box(92, 1268, 500, 948), box(700, 1268, 764, 612)];
    document.querySelectorAll("body > *").forEach((element, i) => {
      vi.spyOn(element, "getBoundingClientRect").mockReturnValue(boxes[i]!);
    });
    expect(freeArea(map)).toEqual({ left: 0, top: 76, right: 348, bottom: 700 });
  });

  it("leaves out the list that a phone has over the map (FTW-366)", () => {
    document.body.innerHTML = '<div class="fp-sheet__panel"></div>';
    vi.spyOn(document.querySelector("div")!, "getBoundingClientRect").mockReturnValue(box(window.innerHeight - 300, 390, 800, 0));
    expect(freeArea(map).bottom).toBe(window.innerHeight - 300);
  });

  it("leaves out the hint of a map window, and not the bar of the page behind it (FTW-342)", () => {
    document.body.innerHTML = '<header class="fp-topbar"></header><p class="fp-map__hint"></p>';
    vi.spyOn(document.querySelector("header")!, "getBoundingClientRect").mockReturnValue(box(182, 374, 246, 8));
    vi.spyOn(document.querySelector("p")!, "getBoundingClientRect").mockReturnValue(box(16, 324, 56, 66));
    expect(freeArea(map).top).toBe(56);
  });

  it("is the part of the map inside the window when nothing covers it", () => {
    expect(freeArea(map)).toEqual({ left: 0, top: 0, right: window.innerWidth - 600, bottom: window.innerHeight });
  });
});
