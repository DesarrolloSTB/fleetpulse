import { afterEach, beforeEach, expect, it, vi } from "vitest";

const W = 200;
const H = 80;
let images: Uint8ClampedArray[];
const disconnect = vi.fn();

/** The parts of a browser that jsdom does not have: the canvas, the size of the element and the brand. */
async function glassOn({ brand = "Chromium", width = W } = {}) {
  images = [];
  const createElement = document.createElement.bind(document);
  vi.spyOn(document, "createElement").mockImplementation((name: string) => {
    if (name !== "canvas") return createElement(name);
    return {
      getContext: () => ({
        createImageData: (w: number, h: number) => ({ data: new Uint8ClampedArray(w * h * 4) }),
        putImageData: (image: { data: Uint8ClampedArray }) => images.push(image.data),
      }),
      toDataURL: () => "data:,",
    } as unknown as HTMLElement;
  });
  vi.stubGlobal("navigator", { userAgentData: { brands: [{ brand }] } });
  vi.stubGlobal("ResizeObserver", class {
    constructor(private draw: () => void) {}
    observe() { this.draw(); }
    disconnect = disconnect;
  });
  const element = document.createElement("div");
  element.style.borderRadius = "20px";
  Object.defineProperties(element, { offsetWidth: { value: width }, offsetHeight: { value: H } });
  const { liquidGlass } = await import("./liquidGlass");
  return { element, clean: liquidGlass(element) };
}

beforeEach(() => vi.resetModules());
afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  document.body.innerHTML = "";
});

it("bends the background at the edge and leaves the center still", async () => {
  await glassOn();
  const pixel = (x: number, y: number) => [...images[0]!.slice((y * W + x) * 4, (y * W + x) * 4 + 2)];
  expect(pixel(W / 2, H / 2)).toEqual([128, 128]);
  expect(pixel(0, H / 2)[0]).toBeGreaterThan(200);
  expect(pixel(W - 1, H / 2)[0]).toBeLessThan(50);
});

it("puts a filter with the size of the element and removes it at the end", async () => {
  const { element, clean } = await glassOn();
  expect(document.querySelector("filter")?.getAttribute("width")).toBe(String(W));
  expect(element.style.getPropertyValue("--fp-lens")).toBe("url(#fp-lens-1)");
  clean?.();
  expect(document.querySelector("filter")).toBeNull();
  expect(disconnect).toHaveBeenCalledOnce();
});

it("keeps the frosted glass of the style sheet in other browsers", async () => {
  const { element } = await glassOn({ brand: "Safari" });
  expect(element.style.getPropertyValue("--fp-lens")).toBe("");
  // The reflection of the edge does not need the lens (FTW-263).
  expect(element.style.getPropertyValue("--fp-lens-light")).toBe("url(data:,)");
});

it("waits while the element is hidden", async () => {
  await glassOn({ width: 0 });
  expect(images).toEqual([]);
});

it("draws the lens of two elements of the same size only once (FTW-243)", async () => {
  const { element } = await glassOn();
  const { liquidGlass } = await import("./liquidGlass");
  liquidGlass(element);
  expect(document.querySelectorAll("filter")).toHaveLength(2);
  expect(images).toHaveLength(2);
});

it("shows the rainbow only in the elements that ask for it (FTW-243)", async () => {
  const { element } = await glassOn();
  expect(document.querySelectorAll("feDisplacementMap")).toHaveLength(1);
  document.body.innerHTML = "";
  element.style.setProperty("--fp-glass-rainbow", "1");
  const { liquidGlass } = await import("./liquidGlass");
  liquidGlass(element);
  expect(document.querySelectorAll("feDisplacementMap")).toHaveLength(3);
});
