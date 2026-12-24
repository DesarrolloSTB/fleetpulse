import { distanceToRouteJs, simplifyRouteJs } from "../dist/index.js";

const QUITO = [-0.180653, -78.467838];
const TOLERANCE_M = 10;
const SIZES = [1_000, 10_000, 100_000];
// Browsers round the clock to 0.1 ms: each sample repeats the call until it covers this many points.
const POINTS_PER_SAMPLE = 100_000;
const WARM_UPS = 5;
const RUNS = 30;
export const MISSING = 'Cannot load WebAssembly from pkg/. Run "pnpm --filter @fleetpulse/wasm run build:wasm" first.';

function generateRoute(count) {
  let state = 93;
  const random = () => {
    state = (Math.imul(state, 1664525) + 1013904223) >>> 0;
    return state / 4294967296;
  };
  const phase = random() * Math.PI * 2;
  const radius = 0.012 + random() * 0.008;
  const points = new Array(count * 2);
  for (let index = 0; index < count; index += 1) {
    const angle = (index / count) * Math.PI * 2;
    const lat = QUITO[0] + Math.sin(angle) * radius + Math.sin(4 * angle + phase) * 0.004;
    const lon = QUITO[1] + Math.cos(angle) * radius * 0.9 + Math.cos(3 * angle + phase) * 0.003;
    points[index * 2] = lat;
    points[index * 2 + 1] = lon;
  }
  return points;
}

export async function loadWasm(wasmBytes) {
  try {
    const moduleUrl = new URL("../pkg/wasm.js", import.meta.url);
    const wasm = await import(moduleUrl.href);
    const wasmUrl = new URL("../pkg/wasm_bg.wasm", import.meta.url);
    await wasm.default({ module_or_path: wasmBytes ?? wasmUrl });
    return wasm;
  } catch (error) {
    throw new Error(MISSING, { cause: error });
  }
}

let sink = 0;
const consume = (result) =>
  (sink += typeof result === "number" ? result : result.length);

function summarize(samples) {
  const sorted = [...samples].sort((left, right) => left - right);
  return { median: (sorted[RUNS / 2 - 1] + sorted[RUNS / 2]) / 2, p95: sorted[Math.ceil(0.95 * RUNS) - 1] };
}

function measure(jsCall, wasmCall, repeats) {
  const samples = { js: [], wasm: [] };
  for (let run = 0; run < WARM_UPS + RUNS; run += 1) {
    const order =
      run % 2 === 0 ? [["js", jsCall], ["wasm", wasmCall]] : [["wasm", wasmCall], ["js", jsCall]];
    for (const [side, call] of order) {
      const started = performance.now();
      for (let index = 0; index < repeats; index += 1) consume(call());
      if (run >= WARM_UPS) samples[side].push((performance.now() - started) / repeats);
    }
  }
  return { js: summarize(samples.js), wasm: summarize(samples.wasm) };
}

export async function runBenchmarks(wasm) {
  const rows = [];
  for (const points of SIZES) {
    const route = generateRoute(points);
    const routeWasm = () => Float64Array.from(route);
    const calls = [
      [
        "simplify_route",
        () => simplifyRouteJs(route, TOLERANCE_M),
        () => Array.from(wasm.simplify_route(routeWasm(), TOLERANCE_M)),
      ],
      [
        "distance_to_route",
        () => distanceToRouteJs(QUITO[0], QUITO[1], route),
        () => wasm.distance_to_route(QUITO[0], QUITO[1], routeWasm()),
      ],
    ];
    if (JSON.stringify(calls[0][1]()) !== JSON.stringify(calls[0][2]())) {
      throw new Error("simplify_route parity check failed");
    }
    if (Math.abs(calls[1][1]() - calls[1][2]()) > 1e-6) {
      throw new Error("distance_to_route parity check failed");
    }
    for (const [operation, jsCall, wasmCall] of calls) {
      const time = measure(jsCall, wasmCall, POINTS_PER_SAMPLE / points);
      rows.push({
        points,
        operation,
        jsMedian: time.js.median,
        jsP95: time.js.p95,
        wasmMedian: time.wasm.median,
        wasmP95: time.wasm.p95,
        ratio: time.js.median / time.wasm.median,
      });
    }
  }
  // Read the checksum so the engine cannot drop the timed calls.
  if (!Number.isFinite(sink)) throw new Error("Benchmark checksum is not finite");
  return rows;
}
