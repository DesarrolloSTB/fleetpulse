import { readFile } from "node:fs/promises";
import { loadWasm, MISSING, runBenchmarks } from "./bench.js";

function formatMarkdown(rows) {
  const header =
    "| Points | Operation | JS median (ms) | JS p95 (ms) | WASM median (ms) | WASM p95 (ms) | JS/WASM |";
  const divider = "| --- | --- | ---: | ---: | ---: | ---: | ---: |";
  const body = rows.map(
    (row) =>
      `| ${row.points} | ${row.operation} | ${row.jsMedian.toFixed(3)} | ${row.jsP95.toFixed(3)} | ${row.wasmMedian.toFixed(3)} | ${row.wasmP95.toFixed(3)} | ${row.ratio.toFixed(2)} |`,
  );
  return [header, divider, ...body].join("\n");
}

try {
  const bytes = new Uint8Array(
    await readFile(new URL("../pkg/wasm_bg.wasm", import.meta.url)),
  );
  const wasm = await loadWasm(bytes);
  const rows = await runBenchmarks(wasm);
  console.log(formatMarkdown(rows));
} catch (error) {
  console.error(error.code === "ENOENT" ? MISSING : error.message);
  globalThis.process.exitCode = 1;
}
