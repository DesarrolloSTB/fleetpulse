import { existsSync } from "node:fs";
import { readFile } from "node:fs/promises";
import { fileURLToPath } from "node:url";
import { describe, expect, it } from "vitest";
import {
  createRouteMath,
  distanceToRouteJs,
  simplifyRouteJs,
} from "./index";

describe("JavaScript route maths", () => {
  it("simplifies by tolerance and ignores a dangling coordinate", () => {
    expect(simplifyRouteJs([0, 0, 0, 0.001, 0, 0.002, 9], 1)).toEqual([
      0, 0, 0, 0.002,
    ]);
    expect(simplifyRouteJs([1, 2], 1)).toEqual([1, 2]);
    expect(simplifyRouteJs([], 1)).toEqual([]);
  });

  it("measures distance to the nearest segment and handles short routes", () => {
    expect(distanceToRouteJs(0.001, 0.001, [0, 0, 0, 0.002, 0, 0.004])).toBeCloseTo(
      111.195,
      1,
    );
    expect(distanceToRouteJs(1, 2, [1, 2])).toBe(0);
    expect(distanceToRouteJs(1, 2, [1, 2, 3])).toBe(0);
    expect(distanceToRouteJs(0, 0, [1])).toBe(Number.POSITIVE_INFINITY);
    expect(distanceToRouteJs(0, 0, [])).toBe(Number.POSITIVE_INFINITY);
  });

  it("uses the JavaScript maths when WebAssembly loading fails", async () => {
    let attempts = 0;
    const routeMath = createRouteMath(async () => {
      attempts += 1;
      throw new Error("not available");
    });
    const route = [0, 0, 0.001, 0.001, 0, 0.002];
    expect(await routeMath.simplifyRoute(route, 50)).toEqual(simplifyRouteJs(route, 50));
    expect(await routeMath.distanceToRoute(0.001, 0.001, route)).toBe(
      distanceToRouteJs(0.001, 0.001, route),
    );
    expect(attempts).toBe(1);
  });
});

const builtWasm = existsSync(fileURLToPath(new URL("../pkg/wasm.js", import.meta.url))) &&
  existsSync(fileURLToPath(new URL("../pkg/wasm_bg.wasm", import.meta.url)));

describe("WebAssembly parity", () => {
  it.skipIf(!builtWasm)("matches the JavaScript implementation", async () => {
    const moduleUrl = new URL("../pkg/wasm.js", import.meta.url);
    const wasmUrl = new URL("../pkg/wasm_bg.wasm", import.meta.url);
    const wasm = (await import(/* @vite-ignore */ moduleUrl.href)) as {
      default(input: { module_or_path: URL | BufferSource }): Promise<unknown>;
      simplify_route(points: Float64Array, toleranceM: number): Float64Array;
      distance_to_route(lat: number, lon: number, route: Float64Array): number;
    };
    await wasm.default({ module_or_path: new Uint8Array(await readFile(wasmUrl)) });
    const routeMath = createRouteMath(async () => wasm);
    const route = [0, 0, 0.001, 0.001, 0, 0.002, 99];
    expect(await routeMath.simplifyRoute(route, 50)).toEqual(simplifyRouteJs(route, 50));
    expect(await routeMath.distanceToRoute(0.001, 0.001, route)).toBeCloseTo(
      distanceToRouteJs(0.001, 0.001, route),
      8,
    );
  });
});
