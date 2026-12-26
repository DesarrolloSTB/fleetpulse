import { render, waitFor } from "@testing-library/react";
import { Map } from "leaflet";
import { afterEach, expect, it, vi } from "vitest";
import { PaintedTiles } from "./PaintedTiles";

const held = vi.hoisted(() => ({ map: null as unknown }));
vi.mock("react-leaflet", () => ({ useMap: () => held.map }));

afterEach(() => {
  vi.restoreAllMocks();
  document.body.innerHTML = "";
});

it("gives each tile the colors of the theme once, and again when the theme changes", async () => {
  const context = { filter: "", drawImage: vi.fn() };
  vi.spyOn(HTMLCanvasElement.prototype, "getContext").mockReturnValue(context as never);
  const images: HTMLImageElement[] = [];
  vi.spyOn(globalThis, "Image").mockImplementation(function () {
    const image = document.createElement("img");
    images.push(image);
    return image;
  });
  const box = document.body.appendChild(document.createElement("div"));
  Object.defineProperties(box, { clientWidth: { value: 200 }, clientHeight: { value: 200 } });
  const map = new Map(box, { center: [0, 0], zoom: 3 });
  held.map = map;
  document.documentElement.style.setProperty("--fp-map-colors", "grayscale(1)");

  const { unmount } = render(<PaintedTiles url="/{z}/{x}/{y}.png" attribution="OSM" />);
  const first = images.length;
  expect(first).toBeGreaterThan(0);
  images[0]!.onload!(new Event("load"));
  expect(context.filter).toBe("grayscale(1)");
  expect(context.drawImage).toHaveBeenCalledExactlyOnceWith(images[0], 0, 0);
  // A tile that does not arrive leaves its place empty.
  images[1]?.onerror!(new Event("error"));
  expect(context.drawImage).toHaveBeenCalledOnce();

  document.documentElement.dataset.theme = "dark";
  await waitFor(() => expect(images.length).toBeGreaterThan(first));
  unmount();
  expect(box.querySelectorAll("canvas")).toHaveLength(0);
  map.remove();
});
