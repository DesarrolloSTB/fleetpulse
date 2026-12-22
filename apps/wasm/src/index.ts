const EARTH_RADIUS_M = 6_371_008.8;

export interface RouteMath {
  simplifyRoute(points: number[], toleranceM: number): Promise<number[]>;
  distanceToRoute(lat: number, lon: number, route: number[]): Promise<number>;
}

interface WasmExports {
  default(input: { module_or_path: URL | BufferSource }): Promise<unknown>;
  simplify_route(points: Float64Array, toleranceM: number): Float64Array;
  distance_to_route(lat: number, lon: number, route: Float64Array): number;
}

function coordinatePair(points: number[], index: number): [number, number] {
  const lat = points[index * 2];
  const lon = points[index * 2 + 1];
  if (lat === undefined || lon === undefined) {
    throw new RangeError("Route coordinate pair is incomplete");
  }
  return [lat, lon];
}

function pointSegmentDistanceM(
  lat: number,
  lon: number,
  startLat: number,
  startLon: number,
  endLat: number,
  endLon: number,
): number {
  const scaleX = Math.cos((startLat * Math.PI) / 180) * EARTH_RADIUS_M;
  const endX = ((endLon - startLon) * Math.PI * scaleX) / 180;
  const endY = ((endLat - startLat) * Math.PI * EARTH_RADIUS_M) / 180;
  const pointX = ((lon - startLon) * Math.PI * scaleX) / 180;
  const pointY = ((lat - startLat) * Math.PI * EARTH_RADIUS_M) / 180;
  const lengthSquared = endX * endX + endY * endY;
  const fraction =
    lengthSquared === 0
      ? 0
      : Math.max(0, Math.min(1, (pointX * endX + pointY * endY) / lengthSquared));
  const offsetX = pointX - fraction * endX;
  const offsetY = pointY - fraction * endY;
  return Math.sqrt(offsetX * offsetX + offsetY * offsetY);
}

export function simplifyRouteJs(points: number[], toleranceM: number): number[] {
  const count = Math.floor(points.length / 2);
  if (count <= 2) return points.slice(0, count * 2);

  const tolerance = Number.isFinite(toleranceM) ? Math.max(0, toleranceM) : 0;
  const keep = new Array<boolean>(count).fill(false);
  keep[0] = true;
  keep[count - 1] = true;
  const ranges: Array<[number, number]> = [[0, count - 1]];
  while (ranges.length > 0) {
    const range = ranges.pop();
    if (!range) break;
    const [start, end] = range;
    const [startLat, startLon] = coordinatePair(points, start);
    const [endLat, endLon] = coordinatePair(points, end);
    let farthest = 0;
    let farthestIndex = start;
    for (let index = start + 1; index < end; index += 1) {
      const [lat, lon] = coordinatePair(points, index);
      const distance = pointSegmentDistanceM(
        lat,
        lon,
        startLat,
        startLon,
        endLat,
        endLon,
      );
      if (distance > farthest) {
        farthest = distance;
        farthestIndex = index;
      }
    }
    if (farthest > tolerance) {
      keep[farthestIndex] = true;
      ranges.push([start, farthestIndex], [farthestIndex, end]);
    }
  }

  const simplified: number[] = [];
  for (let index = 0; index < count; index += 1) {
    if (keep[index] === true) simplified.push(...coordinatePair(points, index));
  }
  return simplified;
}

export function distanceToRouteJs(lat: number, lon: number, route: number[]): number {
  const count = Math.floor(route.length / 2);
  if (count === 0) return Number.POSITIVE_INFINITY;
  if (count === 1) {
    const [pointLat, pointLon] = coordinatePair(route, 0);
    return pointSegmentDistanceM(lat, lon, pointLat, pointLon, pointLat, pointLon);
  }

  let nearest = Number.POSITIVE_INFINITY;
  for (let index = 0; index < count - 1; index += 1) {
    const [startLat, startLon] = coordinatePair(route, index);
    const [endLat, endLon] = coordinatePair(route, index + 1);
    nearest = Math.min(
      nearest,
      pointSegmentDistanceM(
        lat,
        lon,
        startLat,
        startLon,
        endLat,
        endLon,
      ),
    );
  }
  return nearest;
}

async function loadWasm(): Promise<WasmExports> {
  const moduleUrl = new URL("../pkg/wasm.js", import.meta.url);
  const wasmUrl = new URL("../pkg/wasm_bg.wasm", import.meta.url);
  const wasm = (await import(/* @vite-ignore */ moduleUrl.href)) as WasmExports;
  await wasm.default({ module_or_path: wasmUrl });
  return wasm;
}

export function createRouteMath(loader: () => Promise<WasmExports> = loadWasm): RouteMath {
  let wasmPromise: Promise<WasmExports | undefined> | undefined;
  const wasm = () => {
    wasmPromise ??= loader().catch(() => undefined);
    return wasmPromise;
  };
  return {
    async simplifyRoute(points, toleranceM) {
      const module = await wasm();
      return module
        ? Array.from(module.simplify_route(Float64Array.from(points), toleranceM))
        : simplifyRouteJs(points, toleranceM);
    },
    async distanceToRoute(lat, lon, route) {
      const module = await wasm();
      return module
        ? module.distance_to_route(lat, lon, Float64Array.from(route))
        : distanceToRouteJs(lat, lon, route);
    },
  };
}

const routeMath = createRouteMath();
export const simplifyRoute = routeMath.simplifyRoute;
export const distanceToRoute = routeMath.distanceToRoute;
