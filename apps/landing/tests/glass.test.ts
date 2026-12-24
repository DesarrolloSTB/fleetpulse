import { afterEach, beforeEach, expect, it, vi } from "vitest";

const W = 200;
const H = 80;
let images: Uint8ClampedArray[];
let classes: string[];
let holder: { innerHTML: string };
let glass: { offsetWidth: number; offsetHeight: number; style: Record<string, unknown> };

/** The few browser parts that the glass uses: a canvas, one .glass element and its size. */
function openPage({ brand = "Chromium", solid = false, width = W } = {}) {
  images = [];
  classes = [];
  holder = { innerHTML: "" };
  glass = { offsetWidth: width, offsetHeight: H, style: { setProperty: vi.fn() } };
  const canvas = {
    getContext: () => ({
      createImageData: (w: number, h: number) => ({ data: new Uint8ClampedArray(w * h * 4) }),
      putImageData: (image: { data: Uint8ClampedArray }) => images.push(image.data),
    }),
    toDataURL: () => `data:${images.length}`,
  };
  vi.stubGlobal("navigator", { userAgentData: { brands: [{ brand }] } });
  vi.stubGlobal("matchMedia", () => ({ matches: solid }));
  vi.stubGlobal("getComputedStyle", () => ({ borderRadius: "20px" }));
  vi.stubGlobal("ResizeObserver", class { constructor(private draw: () => void) {} observe() { this.draw(); } });
  vi.stubGlobal("document", {
    createElement: () => canvas,
    createElementNS: () => ({ setAttribute: vi.fn(), appendChild: () => holder }),
    body: { append: vi.fn() },
    documentElement: { classList: { add: (name: string) => classes.push(name) } },
    querySelectorAll: () => [glass],
  });
  return import("../src/lib/glass");
}

beforeEach(() => vi.resetModules());
afterEach(() => vi.unstubAllGlobals());

it("bends the background at the edge and leaves the center still", async () => {
  await openPage();
  const pixel = (x: number, y: number) => [...images[0].slice((y * W + x) * 4, (y * W + x) * 4 + 2)];
  expect(pixel(W / 2, H / 2)).toEqual([128, 128]);
  expect(pixel(0, H / 2)[0]).toBeGreaterThan(200);
  expect(pixel(W - 1, H / 2)[0]).toBeLessThan(50);
});

it("puts the filter with the size of the element behind it", async () => {
  await openPage();
  expect(classes).toEqual(["lens"]);
  expect(holder.innerHTML).toContain(`<filter id="glass-0" filterUnits="userSpaceOnUse" x="0" y="0" width="${W}" height="${H}"`);
  expect(glass.style.backdropFilter).toContain("url(#glass-0)");
});

it.each([
  ["another browser", { brand: "Safari" }],
  ["reduced transparency", { solid: true }],
])("keeps the glass of the style sheet with %s", async (_, page) => {
  await openPage(page);
  expect(classes).toEqual([]);
  expect(glass.style.backdropFilter).toBeUndefined();
});

it("waits while the element is hidden", async () => {
  await openPage({ width: 0 });
  expect(images).toEqual([]);
});
